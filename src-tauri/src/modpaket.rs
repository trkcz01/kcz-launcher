// Mod paketleri (Modrinth .mrpack): arama, "Kur ve oyna", güncelleme.
//
// Paket bir PROFİL olarak kurulur: modları profilin kendi mod klasörüne iner. Paketin KENDİ OYUN
// KLASÖRÜ vardır (paketler/<id>/oyun = gameDir): config, dünyalar, options.txt, kaynak paketleri
// başka profillere karışmaz. İlk açılışta oyuncunun ayarları (options.txt: tuşlar, dil, ses) ve sunucu
// listesi kopyalanır; kaynak paketleri/shader'lar sabit bağla gelir; KCZ ayarları ve ekran görüntüleri
// oyun kapanınca ortak klasöre geri döner.
//
// Sadece KCZ Client'ın çalıştığı sürümler (26.x, 1.21.1, 1.20.1) ve Fabric. Yarıda kalan kurulum
// tekrar başlatılınca inmiş dosyalar (sha1 tutuyorsa) yeniden inmez; güncelleme de aynı yoldan geçer.
use crate::ortak::*;
use crate::{ayarlar, istemci, modlar, oyun};
use futures_util::StreamExt;
use serde_json::{json, Map, Value};
use std::collections::HashMap;
use std::io::Read;
use std::path::{Component, Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::Arc;

const API: &str = "https://api.modrinth.com/v2";
/// .mrpack içindeki dosyaların inebileceği adresler (Modrinth'in .mrpack kuralı)
const IZINLI: [&str; 4] = [
    "https://cdn.modrinth.com/",
    "https://github.com/",
    "https://raw.githubusercontent.com/",
    "https://gitlab.com/",
];
/// Bozuk ya da kötü niyetli pakete karşı sınırlar
const EN_COK_DOSYA: usize = 1000;
const EN_BUYUK_AYAR: u64 = 256 * 1024 * 1024;
/// Aynı anda inen dosya sayısı
const ESZAMANLI: usize = 6;

static KURULUYOR: AtomicBool = AtomicBool::new(false);

struct Kilit;
impl Drop for Kilit {
    fn drop(&mut self) {
        KURULUYOR.store(false, Ordering::SeqCst);
    }
}

fn kodla(s: &str) -> String {
    url::form_urlencoded::byte_serialize(s.as_bytes()).collect()
}

async fn api(yol: &str) -> Sonuc<Value> {
    json_al(&format!("{API}{yol}")).await.map_err(|e| format!("Modrinth: {e}"))
}

fn surum_sayilari(s: &str) -> Vec<u32> {
    s.split('.').map(|x| x.parse().unwrap_or(0)).collect()
}

/// KCZ Client'ın gömülü olduğu sürümler, yeniden eskiye
fn surumler() -> Vec<String> {
    let mut l: Vec<String> = istemci::desteklenen_surumler().iter().map(|s| s.to_string()).collect();
    l.sort_by_key(|s| std::cmp::Reverse(surum_sayilari(s)));
    l
}

/// Paketin profil kimliği: her paket tek profil (yeniden kurulunca aynı klasör kullanılır)
fn profil_id(proje: &str) -> String {
    let p: String = proje.chars().filter(|c| c.is_ascii_alphanumeric()).take(14).collect();
    format!("mp{p}")
}

fn paket_klasoru(pid: &str) -> PathBuf {
    ana_klasor().join("paketler").join(pid)
}

/// Paketin kendi oyun klasörü (gameDir)
fn oyun_dizini(pid: &str) -> PathBuf {
    paket_klasoru(pid).join("oyun")
}

fn ilerleme(proje: &str, bitti: usize, toplam: usize, yazi: &str) {
    gonder("modpaket-ilerleme", json!({ "proje": proje, "bitti": bitti, "toplam": toplam, "metin": yazi }));
}

/* ---------- Arama ---------- */
pub async fn ara(sorgu: &str, sira: &str, sayfa: u64) -> Sonuc<Value> {
    let sv = surumler();
    if sv.is_empty() {
        return Err("Bu launcher derlemesinde KCZ Client yok.".into());
    }
    let surum_facet: Vec<String> = sv.iter().map(|s| format!("versions:{s}")).collect();
    let facets = json!([["project_type:modpack"], ["categories:fabric"], surum_facet]);
    let sira = if ["relevance", "downloads", "updated", "newest", "follows"].contains(&sira) {
        sira
    } else {
        "relevance"
    };
    let sorgu: String = sorgu.chars().take(100).collect();
    let j = api(&format!(
        "/search?query={}&facets={}&index={sira}&offset={}&limit=20",
        kodla(&sorgu),
        kodla(&facets.to_string()),
        sayfa.min(500) * 20
    ))
    .await?;
    let a = ayarlar::getir();
    let sonuclar: Vec<Value> = j["hits"]
        .as_array()
        .cloned()
        .unwrap_or_default()
        .iter()
        .map(|h| {
            let id = metin(h, "project_id");
            let kurulu = a
                .profiller
                .iter()
                .find(|p| p.paket.as_ref().is_some_and(|k| k.proje == id))
                .map(|p| p.id.clone());
            // Yeniden eskiye (kartta sürüm seçimi bu sırayla)
            let paket_surumleri: Vec<&str> = h["versions"].as_array().map(|v| v.iter().filter_map(|x| x.as_str()).collect()).unwrap_or_default();
            let uygun: Vec<String> = sv.iter().filter(|s| paket_surumleri.contains(&s.as_str())).cloned().collect();
            json!({
                "id": id, "slug": metin(h, "slug"), "ad": metin(h, "title"), "yazar": metin(h, "author"),
                "aciklama": metin(h, "description"),
                "ikon": h.get("icon_url").cloned().unwrap_or(Value::Null),
                "indirme": h["downloads"].as_u64().unwrap_or(0),
                "surumler": uygun, "profil": kurulu
            })
        })
        .collect();
    Ok(json!({ "toplam": j["total_hits"].as_u64().unwrap_or(0), "sonuclar": sonuclar }))
}

/* ---------- Yollar ---------- */
/// Paketteki göreli yol güvenli mi? (mutlak yol, "..", sürücü harfi, ters bölü yok)
fn guvenli(yol: &str) -> Option<PathBuf> {
    if yol.is_empty() || yol.contains('\\') || yol.contains(':') {
        return None;
    }
    let mut sonuc = PathBuf::new();
    for c in Path::new(yol).components() {
        match c {
            Component::Normal(x) => sonuc.push(x),
            _ => return None,
        }
    }
    (!sonuc.as_os_str().is_empty()).then_some(sonuc)
}

/// Paketteki dosya nereye gider: mods/x.jar → profilin mod klasörü; geri kalan her şey (config,
/// options.txt, kaynak paketleri, dünyalar...) → paketin kendi oyun klasörü. Dönen bool: oyun klasörüne mi.
fn hedef_yolu(goreli: &Path, mod_klasoru: &Path, oyun_dizini: &Path) -> Option<(PathBuf, bool)> {
    let mut parca = goreli.components();
    let ust = parca.next()?.as_os_str().to_str()?.to_string();
    if ust.eq_ignore_ascii_case("mods") {
        let kalan: Vec<_> = parca.collect();
        // Fabric alt klasörlerdeki jar'ları yüklemez
        if kalan.len() != 1 {
            return None;
        }
        let ad = kalan[0].as_os_str().to_str()?.to_string();
        return ad.to_lowercase().ends_with(".jar").then(|| (mod_klasoru.join(ad), false));
    }
    Some((oyun_dizini.join(goreli), true))
}

/// ESKİ kurulum (0.0.110 ve öncesi): paketin ortak oyun klasörüne koyduğu ayar dosyaları
fn koyulanlari_oku(pid: &str) -> Vec<String> {
    std::fs::read_to_string(paket_klasoru(pid).join("koyulanlar.json"))
        .ok()
        .and_then(|m| serde_json::from_str(&m).ok())
        .unwrap_or_default()
}

/// Eski kurulumun ortak klasöre koyduğu dosyaları kaldırır: yedeği varsa oyuncunun asıl hali geri gelir.
/// Dönen: geri konan dosya sayısı
fn ortak_klasoru_geri_al(pid: &str) -> usize {
    let pk = paket_klasoru(pid);
    let yedek = pk.join("yedek");
    let ortak = kurulum_klasoru();
    let mut geri = 0;
    for k in koyulanlari_oku(pid) {
        let Some(goreli) = guvenli(&k.replace('\\', "/")) else { continue };
        let hedef = ortak.join(&goreli);
        let asil = yedek.join(&goreli);
        if asil.is_file() {
            if std::fs::copy(&asil, &hedef).is_ok() {
                geri += 1;
            }
        } else {
            let _ = std::fs::remove_file(&hedef);
        }
    }
    let _ = std::fs::remove_file(pk.join("koyulanlar.json"));
    let _ = std::fs::remove_dir_all(&yedek);
    geri
}

/// Eski usul kurulmuş paketi kendi klasörüne taşı: koyduğu ayarlar paketin klasörüne kopyalanır,
/// ortak klasör oyuncunun asıl haline döner.
fn eski_yerlesimi_tasi(pid: &str, d: &Path) {
    let liste = koyulanlari_oku(pid);
    if liste.is_empty() {
        return;
    }
    let ortak = kurulum_klasoru();
    for k in &liste {
        let Some(g) = guvenli(&k.replace('\\', "/")) else { continue };
        let (kaynak, hedef) = (ortak.join(&g), d.join(&g));
        if kaynak.is_file() && !hedef.exists() {
            if let Some(u) = hedef.parent() {
                let _ = std::fs::create_dir_all(u);
            }
            let _ = std::fs::copy(&kaynak, &hedef);
        }
    }
    let geri = ortak_klasoru_geri_al(pid);
    log(format!("Mod paketi {pid} kendi klasörüne taşındı ({} ayar dosyası, {geri} asıl dosya geri kondu).", liste.len()));
}

/// Klasördeki dosyaları (alt klasörlerle) hedefte yoksa SABİT BAĞLA koy: yer kaplamaz; olmazsa kopyalar
fn bagla(kaynak: &Path, hedef: &Path, derinlik: u8) {
    let Ok(d) = std::fs::read_dir(kaynak) else { return };
    let _ = std::fs::create_dir_all(hedef);
    for e in d.flatten() {
        let (k, h) = (e.path(), hedef.join(e.file_name()));
        let Ok(t) = e.file_type() else { continue };
        if t.is_dir() && derinlik > 0 {
            bagla(&k, &h, derinlik - 1);
        } else if t.is_file() && !h.exists() && std::fs::hard_link(&k, &h).is_err() {
            let _ = std::fs::copy(&k, &h);
        }
    }
}

fn degisme(y: &Path) -> Option<std::time::SystemTime> {
    std::fs::metadata(y).and_then(|m| m.modified()).ok()
}

/// KCZ Client'ın ayar dosyaları (config/kcz-*: HUD yerleşimi, pozlar, oturum geçmişi) ve gelen fotoğraflar:
/// hangi klasörde daha yeniyse o kazanır (her profilde aynı KCZ)
fn kcz_esitle(kaynak: &Path, hedef: &Path) {
    let (kc, hc) = (kaynak.join("config"), hedef.join("config"));
    if let Ok(d) = std::fs::read_dir(&kc) {
        let _ = std::fs::create_dir_all(&hc);
        for e in d.flatten() {
            let ad = e.file_name().to_string_lossy().to_string();
            if !(ad.starts_with("kcz-") || ad.starts_with(".kcz-")) || !e.file_type().is_ok_and(|t| t.is_file()) {
                continue;
            }
            let h = hc.join(&ad);
            let yeni = match (degisme(&e.path()), degisme(&h)) {
                (Some(a), Some(b)) => a > b,
                (_, None) => true,
                _ => false,
            };
            if yeni {
                let _ = std::fs::copy(e.path(), &h);
            }
        }
    }
    bagla(&kc.join("kcz-fotolar"), &hc.join("kcz-fotolar"), 0);
}

/// Oyun açılmadan önce (oyun.rs): paketin oyun klasörünü hazırla ve yolunu ver
pub fn oyun_dizini_hazirla(pid: &str) -> PathBuf {
    let d = oyun_dizini(pid);
    let ortak = kurulum_klasoru();
    let _ = std::fs::create_dir_all(&d);
    eski_yerlesimi_tasi(pid, &d);
    // İlk açılış: oyuncunun tuşları/dili/sesi ve sunucu listesi (paket kendisininkini getirmediyse)
    for ad in ["options.txt", "servers.dat"] {
        let (k, h) = (ortak.join(ad), d.join(ad));
        if k.is_file() && !h.exists() {
            let _ = std::fs::copy(&k, &h);
        }
    }
    // Oyuncunun kaynak paketleri ve shader'ları pakette de seçilebilsin
    for alt in ["resourcepacks", "shaderpacks"] {
        bagla(&ortak.join(alt), &d.join(alt), 4);
    }
    kcz_esitle(&ortak, &d);
    d
}

/// Oyun kapandıktan sonra (oyun.rs): KCZ ayarları ve ekran görüntüleri ortak klasöre
pub fn oturum_bitti(pid: &str) {
    let d = oyun_dizini(pid);
    let ortak = kurulum_klasoru();
    kcz_esitle(&d, &ortak);
    // Ekran görüntüleri tek yerde dursun (launcher'ın galerisi ve fotoğraf gönderme)
    let (ek, eh) = (d.join("screenshots"), ortak.join("screenshots"));
    if let Ok(l) = std::fs::read_dir(&ek) {
        let _ = std::fs::create_dir_all(&eh);
        for e in l.flatten() {
            let ad = e.file_name().to_string_lossy().to_string();
            if !e.file_type().is_ok_and(|t| t.is_file()) {
                continue;
            }
            let mut h = eh.join(&ad);
            if h.exists() {
                h = eh.join(format!("paket-{ad}"));
            }
            if !h.exists() && std::fs::rename(e.path(), &h).is_err() && std::fs::copy(e.path(), &h).is_ok() {
                let _ = std::fs::remove_file(e.path());
            }
        }
    }
}

/// cdn.modrinth.com/data/<proje>/versions/<sürüm>/<dosya> → proje
fn cdn_proje(url: &str) -> Option<String> {
    let p = url.strip_prefix("https://cdn.modrinth.com/data/")?.split('/').next()?;
    (!p.is_empty() && p.len() <= 16 && p.chars().all(|c| c.is_ascii_alphanumeric())).then(|| p.to_string())
}

/* ---------- Kurulum ---------- */
struct Is {
    url: String,
    hedef: PathBuf,
    oyun: bool,
    sha1: String,
    boyut: Option<u64>,
}

/// Paketin şu Minecraft sürümleri için (sıradaki ilk uyan) en yeni Fabric sürümü; kararlı olan öncelikli
async fn en_yeni_surum(id: &str, sv: &[String]) -> Sonuc<Option<Value>> {
    let l = api(&format!(
        "/project/{}/version?loaders={}&game_versions={}",
        kodla(id),
        kodla(r#"["fabric"]"#),
        kodla(&json!(sv).to_string())
    ))
    .await?;
    let l = l.as_array().cloned().unwrap_or_default();
    Ok(sv.iter().find_map(|mc| {
        let uyan: Vec<&Value> = l
            .iter()
            .filter(|v| v["game_versions"].as_array().is_some_and(|g| g.iter().any(|x| x.as_str() == Some(mc))))
            .collect();
        uyan.iter().find(|v| metin(v, "version_type") == "release").or(uyan.first()).map(|v| (*v).clone())
    }))
}

/// Kurulu paketlerin güncellemeleri: { profilId: { surum, mc } } (aynı Minecraft sürümünde kalınır:
/// dünyalar ve ayarlar o sürüme göre)
pub async fn guncellemeler() -> Value {
    let a = ayarlar::getir();
    let mut sonuc = Map::new();
    for p in a.profiller.iter().filter(|p| p.paket.is_some()) {
        let Some(k) = &p.paket else { continue };
        let Ok(Some(v)) = en_yeni_surum(&k.proje, std::slice::from_ref(&p.surum)).await else { continue };
        let (yeni_id, yeni_no) = (metin(&v, "id"), metin(&v, "version_number"));
        let ayni = if k.surum_id.is_empty() { yeni_no == k.surum } else { yeni_id == k.surum_id };
        if !ayni && !yeni_no.is_empty() {
            sonuc.insert(p.id.clone(), json!({ "surum": yeni_no, "mc": p.surum }));
        }
    }
    Value::Object(sonuc)
}

/// Paketi kurar ya da günceller. `mc_istek`: istenen Minecraft sürümü (boşsa KCZ'nin çalıştığı en yenisi)
pub async fn kur(proje: &str, mc_istek: Option<&str>) -> Sonuc<Value> {
    if oyun::mesgul_mu() {
        return Err("Oyun açıkken paket kurulamaz. Önce oyunu kapat.".into());
    }
    if KURULUYOR.swap(true, Ordering::SeqCst) {
        return Err("Başka bir paket kuruluyor, bitmesini bekle.".into());
    }
    let _kilit = Kilit;
    let proje: String = proje.chars().filter(|c| c.is_ascii_alphanumeric() || "-_".contains(*c)).take(64).collect();
    if proje.is_empty() {
        return Err("Geçersiz paket.".into());
    }
    let ana = api(&format!("/project/{}", kodla(&proje))).await?;
    if metin(&ana, "project_type") != "modpack" {
        return Err("Bu bir mod paketi değil.".into());
    }
    let id = metin(&ana, "id");
    let baslik = {
        let t = metin(&ana, "title");
        if t.is_empty() {
            metin(&ana, "slug")
        } else {
            t
        }
    };
    let mut sv = surumler();
    if let Some(m) = mc_istek.filter(|m| !m.is_empty()) {
        if !sv.iter().any(|s| s == m) {
            return Err(format!("KCZ, Minecraft {m} ile çalışmıyor ({}).", sv.join(", ")));
        }
        sv = vec![m.to_string()];
    }
    ilerleme(&id, 0, 0, "Paket bilgisi alınıyor…");

    // Fabric + KCZ'nin çalıştığı (istenen ya da en yeni) Minecraft sürümü için paketin en yeni kararlı sürümü
    let surum = en_yeni_surum(&id, &sv)
        .await?
        .ok_or_else(|| format!("{baslik} paketinin {} için Fabric sürümü yok.", sv.join(", ")))?;

    let dosyalar = surum["files"].as_array().cloned().unwrap_or_default();
    let mrpack = dosyalar
        .iter()
        .find(|f| f["primary"].as_bool() == Some(true) && metin(f, "filename").ends_with(".mrpack"))
        .or_else(|| dosyalar.iter().find(|f| metin(f, "filename").ends_with(".mrpack")))
        .cloned()
        .ok_or("Paket dosyası (.mrpack) bulunamadı.")?;
    let url = metin(&mrpack, "url");
    if !url.starts_with("https://cdn.modrinth.com/") {
        return Err("Beklenmeyen indirme adresi.".into());
    }
    let pid = profil_id(&id);
    let pk = paket_klasoru(&pid);
    let gecici = pk.join("paket.mrpack");
    ilerleme(&id, 0, 0, "Paket indiriliyor…");
    indir(&url, &gecici, mrpack["hashes"]["sha1"].as_str(), mrpack["size"].as_u64(), |_, _| {}).await?;

    // İçindekiler listesi
    let g = gecici.clone();
    let index: Value = tokio::task::spawn_blocking(move || -> Sonuc<Value> {
        let f = std::fs::File::open(&g).h()?;
        let mut z = zip::ZipArchive::new(f).map_err(|_| "Paket dosyası bozuk.".to_string())?;
        let mut d = z.by_name("modrinth.index.json").map_err(|_| "Paketin içindekiler listesi yok.".to_string())?;
        if d.size() > 20 * 1024 * 1024 {
            return Err("Paketin içindekiler listesi çok büyük.".into());
        }
        let mut s = String::new();
        d.read_to_string(&mut s).h()?;
        serde_json::from_str(&s).map_err(|_| "Paketin içindekiler listesi okunamadı.".to_string())
    })
    .await
    .h()??;
    if index["formatVersion"].as_u64() != Some(1) || metin(&index, "game") != "minecraft" {
        return Err("Bu paketin biçimi desteklenmiyor.".into());
    }
    let bag = &index["dependencies"];
    let mc = metin(bag, "minecraft");
    if istemci::jar_bul(&mc).is_none() {
        return Err(format!("{baslik} Minecraft {mc} istiyor; KCZ şu an {} ile çalışıyor.", sv.join(", ")));
    }
    if bag.get("fabric-loader").is_none() || ["forge", "neoforge", "quilt-loader"].iter().any(|k| bag.get(*k).is_some()) {
        return Err("Şimdilik sadece Fabric paketleri kurulabiliyor.".into());
    }

    // İnecek dosyalar
    let mod_klasoru = modlar::profil_klasoru("fabric", &mc, Some(&format!("profil:{pid}")));
    let od = oyun_dizini(&pid);
    std::fs::create_dir_all(&od).h()?;
    eski_yerlesimi_tasi(&pid, &od);
    let liste = index["files"].as_array().cloned().unwrap_or_default();
    if liste.len() > EN_COK_DOSYA {
        return Err("Pakette çok fazla dosya var.".into());
    }
    let mut isler: Vec<Is> = vec![];
    let mut atlanan: Vec<String> = vec![];
    for f in &liste {
        let yol = metin(f, "path");
        if metin(&f["env"], "client") == "unsupported" {
            continue;
        }
        let Some(goreli) = guvenli(&yol) else {
            atlanan.push(yol);
            continue;
        };
        let Some((hedef, oyun)) = hedef_yolu(&goreli, &mod_klasoru, &od) else {
            atlanan.push(yol);
            continue;
        };
        let adres = f["downloads"]
            .as_array()
            .and_then(|d| d.iter().filter_map(|u| u.as_str()).find(|u| IZINLI.iter().any(|i| u.starts_with(i))))
            .map(String::from);
        let sha1 = metin(&f["hashes"], "sha1").to_lowercase();
        let (Some(adres), false) = (adres, sha1.is_empty()) else {
            atlanan.push(yol);
            continue;
        };
        isler.push(Is { url: adres, hedef, oyun, sha1, boyut: f["fileSize"].as_u64() });
    }
    // Modların listede görünen adı ve simgesi için (dosya adı, Modrinth projesi)
    let mod_dosyalari: Vec<(String, Option<String>)> = isler
        .iter()
        .filter(|i| !i.oyun)
        .filter_map(|i| i.hedef.file_name().map(|a| (a.to_string_lossy().to_string(), cdn_proje(&i.url))))
        .collect();
    let mut ayar_sayisi = isler.iter().filter(|i| i.oyun).count();

    // İndirme: aynı anda birkaç dosya, sha1 tutan dosya tekrar inmez
    let toplam = isler.len();
    let bitti = Arc::new(AtomicUsize::new(0));
    ilerleme(&id, 0, toplam, &format!("Dosyalar iniyor (0/{toplam})…"));
    let hatalar: Vec<String> = futures_util::stream::iter(isler.into_iter().map(|is| {
        let (bitti, id) = (bitti.clone(), id.clone());
        async move {
            let hazir = dosya_sha1(&is.hedef).is_some_and(|s| s == is.sha1);
            let sonuc = if hazir {
                Ok(())
            } else {
                indir(&is.url, &is.hedef, Some(&is.sha1), is.boyut, |_, _| {}).await.map(|_| ())
            };
            let n = bitti.fetch_add(1, Ordering::SeqCst) + 1;
            ilerleme(&id, n, toplam, &format!("Dosyalar iniyor ({n}/{toplam})…"));
            sonuc.err()
        }
    }))
    .buffer_unordered(ESZAMANLI)
    .filter_map(|x| async move { x })
    .collect()
    .await;
    if !hatalar.is_empty() {
        log(format!("Mod paketi ({baslik}): {} dosya inemedi: {}", hatalar.len(), hatalar.join(" | ")));
        return Err(format!(
            "{} dosya indirilemedi ({}). Tekrar dene: inenler yeniden inmez.",
            hatalar.len(),
            hatalar[0]
        ));
    }

    // Paketin içindeki ayar dosyaları ve modlar (overrides; client-overrides sonra, üstün gelir)
    ilerleme(&id, toplam, toplam, "Ayar dosyaları yerleştiriliyor…");
    let (g, mk, od2) = (gecici.clone(), mod_klasoru.clone(), od.clone());
    let (ek_modlar, ek_oyun) = tokio::task::spawn_blocking(move || -> Sonuc<(Vec<String>, Vec<String>)> {
        let f = std::fs::File::open(&g).h()?;
        let mut z = zip::ZipArchive::new(f).map_err(|_| "Paket dosyası bozuk.".to_string())?;
        let (mut modlar_, mut oyun_) = (vec![], vec![]);
        for on_ek in ["overrides/", "client-overrides/"] {
            for i in 0..z.len() {
                let mut d = z.by_index(i).h()?;
                if d.is_dir() || d.size() > EN_BUYUK_AYAR {
                    continue;
                }
                let ad = d.name().to_string();
                let Some(goreli) = ad.strip_prefix(on_ek).and_then(guvenli) else { continue };
                let Some((hedef, oyun)) = hedef_yolu(&goreli, &mk, &od2) else { continue };
                if let Some(u) = hedef.parent() {
                    std::fs::create_dir_all(u).h()?;
                }
                let mut c = std::fs::File::create(&hedef).h()?;
                std::io::copy(&mut d, &mut c).h()?;
                if oyun {
                    oyun_.push(goreli.to_string_lossy().to_string());
                } else if let Some(a) = hedef.file_name() {
                    modlar_.push(a.to_string_lossy().to_string());
                }
            }
        }
        Ok((modlar_, oyun_))
    })
    .await
    .h()??;
    ayar_sayisi += ek_oyun.len();

    // Mod klasöründe paketin olmayan eski jar'lar (yeniden kurulumdan kalan) kaldırılır
    let olmasi_gereken: Vec<String> = mod_dosyalari
        .iter()
        .map(|(a, _)| a.to_lowercase())
        .chain(ek_modlar.iter().map(|a| a.to_lowercase()))
        .collect();
    if let Ok(d) = std::fs::read_dir(&mod_klasoru) {
        for e in d.flatten() {
            let ad = e.file_name().to_string_lossy().to_lowercase();
            let temel = ad.strip_suffix(".disabled").unwrap_or(&ad).to_string();
            if temel.ends_with(".jar") && !olmasi_gereken.contains(&temel) {
                let _ = std::fs::remove_file(e.path());
            }
        }
    }

    // Mod listesinde ad ve simge görünsün (Modrinth'ten toplu, tek seferde 100)
    let mut projeler: Vec<String> = mod_dosyalari.iter().filter_map(|(_, p)| p.clone()).collect();
    projeler.sort();
    projeler.dedup();
    let mut bilgi: HashMap<String, Value> = HashMap::new();
    for parca in projeler.chunks(100) {
        if let Ok(v) = api(&format!("/projects?ids={}", kodla(&json!(parca).to_string()))).await {
            for p in v.as_array().cloned().unwrap_or_default() {
                bilgi.insert(metin(&p, "id"), p);
            }
        }
    }
    let mut kayit = Map::new();
    for (dosya, proje) in mod_dosyalari.iter().map(|(a, p)| (a.clone(), p.clone())).chain(ek_modlar.iter().map(|a| (a.clone(), None))) {
        let b = proje.as_ref().and_then(|p| bilgi.get(p));
        let ad = b.map(|x| metin(x, "title")).filter(|t| !t.is_empty()).unwrap_or_else(|| dosya.clone());
        kayit.insert(
            dosya,
            json!({
                "proje": proje.clone().unwrap_or_default(), "slug": b.map(|x| metin(x, "slug")).unwrap_or_default(),
                "ad": ad, "ikon": b.and_then(|x| x.get("icon_url").cloned()).unwrap_or(Value::Null),
                "surum": "", "yan": false, "paket": true
            }),
        );
    }
    let mod_sayisi = kayit.len();
    modlar::kayit_yaz(&mod_klasoru, &kayit);

    // Profil olarak kaydet ve seç (güncellemede oyuncunun verdiği ad, simge ve sıra korunur)
    let a = ayarlar::getir();
    let eski = a.profiller.iter().find(|p| p.id == pid).cloned();
    let ikon = metin(&ana, "icon_url");
    let ikon = if ikon.starts_with("https://cdn.modrinth.com/") { ikon } else { String::new() };
    let ad: String = eski.as_ref().map(|p| p.ad.clone()).filter(|x| !x.is_empty()).unwrap_or_else(|| baslik.chars().take(32).collect());
    let paket_surumu = metin(&surum, "version_number");
    let yeni = json!({
        "id": pid, "ad": ad, "ikon": eski.as_ref().map(|p| p.ikon.clone()).filter(|x| !x.is_empty()).unwrap_or_else(|| "kup".into()),
        "surum": mc, "yukleyici": "fabric",
        "paket": { "proje": id, "slug": metin(&ana, "slug"), "surum": paket_surumu, "ikon": ikon, "surumId": metin(&surum, "id") }
    });
    let mut profiller: Vec<Value> = a
        .profiller
        .iter()
        .map(|p| if p.id == pid { yeni.clone() } else { serde_json::to_value(p).unwrap_or(Value::Null) })
        .filter(|v| !v.is_null())
        .collect();
    if eski.is_none() {
        profiller.push(yeni);
    }
    ayarlar::kaydet(&json!({ "profiller": profiller, "seciliProfil": pid, "aktifSecim": "profil", "solSekme": "profil" }));
    let _ = std::fs::remove_file(&gecici);
    if !atlanan.is_empty() {
        log(format!("Mod paketi ({baslik}): alınmayan dosyalar: {}", atlanan.join(", ")));
    }
    let eylem = if eski.is_some() { "güncellendi" } else { "kuruldu" };
    log(format!("Mod paketi {eylem}: {baslik} {paket_surumu} (Minecraft {mc}, {mod_sayisi} mod, {ayar_sayisi} ayar dosyası)"));
    ilerleme(&id, toplam, toplam, "Hazır ✓");
    Ok(json!({
        "id": pid, "ad": ad, "surum": mc, "paketSurumu": paket_surumu, "modSayisi": mod_sayisi,
        "ayarSayisi": ayar_sayisi, "atlanan": atlanan.len(), "guncelleme": eski.is_some()
    }))
}

/* ---------- Silme ---------- */
/// Paket profilini siler: modları gider, değiştirdiği ayar dosyaları eski haline döner.
pub fn sil(pid: &str) -> Sonuc<Value> {
    if oyun::mesgul_mu() {
        return Err("Oyun açıkken paket silinemez. Önce oyunu kapat.".into());
    }
    if pid.is_empty() || !pid.chars().all(|c| c.is_ascii_alphanumeric()) {
        return Err("Geçersiz paket.".into());
    }
    let a = ayarlar::getir();
    let p = a
        .profiller
        .iter()
        .find(|p| p.id == pid && p.paket.is_some())
        .cloned()
        .ok_or("Paket bulunamadı.")?;
    let profiller: Vec<Value> = a
        .profiller
        .iter()
        .filter(|x| x.id != pid)
        .filter_map(|x| serde_json::to_value(x).ok())
        .collect();
    let mut degisim = json!({ "profiller": profiller });
    if a.secili_profil == pid {
        degisim["seciliProfil"] = json!("");
        degisim["aktifSecim"] = json!("sunucu");
    }
    ayarlar::kaydet(&degisim);

    // Eski usul kurulumun ortak klasöre koyduğu dosyalar: yedeği varsa asıl hali geri, yoksa silinir
    let pk = paket_klasoru(pid);
    let geri = ortak_klasoru_geri_al(pid);
    // Paketin dünyaları silinmez: oyun klasöründe paket-dunyalari/<paket> altına taşınır
    let mut dunya = 0;
    let saves = oyun_dizini(pid).join("saves");
    if let Ok(l) = std::fs::read_dir(&saves) {
        let ad: String = p.ad.chars().map(|c| if c.is_alphanumeric() || " ._-".contains(c) { c } else { '_' }).collect();
        let hedef = kurulum_klasoru().join("paket-dunyalari").join(format!("{} {}", ad.trim(), chrono::Local::now().format("%Y-%m-%d %H-%M")));
        for e in l.flatten().filter(|e| e.path().join("level.dat").is_file()) {
            let _ = std::fs::create_dir_all(&hedef);
            if std::fs::rename(e.path(), hedef.join(e.file_name())).is_ok() {
                dunya += 1;
            }
        }
    }
    let _ = std::fs::remove_dir_all(modlar::profil_klasoru(&p.yukleyici, &p.surum, Some(&format!("profil:{pid}"))));
    let _ = std::fs::remove_dir_all(&pk);
    log(format!("Mod paketi silindi: {} ({geri} ayar dosyası eski haline döndü, {dunya} dünya saklandı)", p.ad));
    Ok(json!({ "ad": p.ad, "geriDonen": geri, "dunya": dunya }))
}
