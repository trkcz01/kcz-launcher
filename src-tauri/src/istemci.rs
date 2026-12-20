// KCZ Client: launcher'a gömülü oyun içi menü modu, ayarlarının oyunla eşitlenmesi
// ve eklentiler (shader, sesli sohbet, oyun kaydı).
use crate::ayarlar::{self, Ayarlar, Istemci};
use crate::ortak::*;
use crate::performans;
use serde_json::{json, Value};
use std::path::PathBuf;

// Derleme sırasında istemci-mod/cikti/kcz-client-<sürüm>.jar dosyalarından oluşturulur
include!(concat!(env!("OUT_DIR"), "/istemci_jarlar.rs"));

/// Bu Minecraft sürümü için gömülü KCZ Client var mı? (26.3 -> 26.3, 26.3.1 ...)
pub fn jar_bul(mc: &str) -> Option<&'static [u8]> {
    JARLAR
        .iter()
        .filter(|(v, _)| mc == *v || mc.starts_with(&format!("{v}.")))
        .max_by_key(|(v, _)| v.len())
        .map(|(_, b)| *b)
}

pub fn desteklenen_surumler() -> Vec<&'static str> {
    JARLAR.iter().map(|(v, _)| *v).collect()
}

fn mod_yukleyici_fabric(tur: &str) -> bool {
    tur == "fabric" || tur == "quilt"
}

/// Vanilla seçiliyken bile oyunun Fabric ile açılmasını gerektiren bir özellik açık mı?
pub fn fabric_gerekli(a: &Ayarlar, mc: &str) -> bool {
    let i = &a.istemci;
    (i.acik && jar_bul(mc).is_some()) || i.sesli_sohbet || i.uzak_gorus || i.kayit || secili_shader(i).is_some()
}

/// KCZ Client'ın 3D tekrarı bu açılışta var mı (sadece 26.x jar'larında; "Oyun kaydı" açıksa oyun onu yükler)
fn tekrar_var(mc: &str, tur: &str, i: &Istemci) -> bool {
    i.acik && mod_yukleyici_fabric(tur) && mc.starts_with("26.") && jar_bul(mc).is_some()
}

/// Oyun içi menünün gördüğü tema: Siyah + gri tema rengi eski Gri teması gibi görünür (kedi, taş tuğla)
fn oyun_temasi(a: &Ayarlar) -> &str {
    if a.tema == "siyah" && a.tema_rengi == "gri" {
        "gri"
    } else {
        &a.tema
    }
}

/// Launcher temasının oyundaki menü renkleri (Siyah'ta seçilen tema rengiyle)
fn tema_renkleri(tema: &str, tema_rengi: &str) -> (&'static str, &'static str) {
    if tema == "siyah" {
        if let Some((_, z, z2)) = crate::ayarlar::TEMA_RENKLERI.iter().find(|(id, ..)| *id == tema_rengi) {
            return (z, z2);
        }
    }
    match tema {
        "siyah" => ("#0a0a0a", "#000000"),
        "performans" => ("#0a0a0a", "#000000"),
        "sade" => ("#121215", "#08080a"),
        "cam" => ("#161b25", "#080b11"),
        "sinema" => ("#1d1230", "#0a0614"),
        "gece" => ("#141640", "#04061a"),
        _ => ("#232328", "#0d0d10"),
    }
}

fn ayar_dosyasi() -> PathBuf {
    oyun_klasoru().join("config").join("kcz-client.json")
}

/// Oyunu açmadan önce: launcher ayarlarını ve tema renklerini oyundaki menüye yaz
pub fn ayar_yaz(a: &Ayarlar) {
    let yol = ayar_dosyasi();
    let mut j: Value = std::fs::read_to_string(&yol)
        .ok()
        .and_then(|m| serde_json::from_str(&m).ok())
        .filter(|v: &Value| v.is_object())
        .unwrap_or_else(|| json!({}));
    let i = &a.istemci;
    let (zemin, zemin2) = tema_renkleri(&a.tema, &a.tema_rengi);
    let tema_adi = oyun_temasi(a);
    for (k, v) in [
        ("zoom", json!(i.zoom)),
        ("zoomKat", json!(i.zoom_kat)),
        ("zoomBaslangic", json!(i.zoom_baslangic)),
        ("fps", json!(i.fps)),
        ("ping", json!(i.ping)),
        ("tuslar", json!(i.tuslar)),
        ("koordinat", json!(i.koordinat)),
        ("zirh", json!(i.zirh)),
        ("iksir", json!(i.iksir)),
        ("cps", json!(i.cps)),
        ("eldeki", json!(i.eldeki)),
        ("okSayisi", json!(i.ok_sayisi)),
        ("totem", json!(i.totem)),
        ("hiz", json!(i.hiz)),
        ("saat", json!(i.saat)),
        ("surekliKos", json!(i.surekli_kos)),
        ("egilmeTut", json!(i.egilme_tut)),
        ("komutCarki", json!(i.komut_carki)),
        // Özel nişangah kaldırıldı: oyunun kendi nişangahı kullanılır
        ("nisangah", json!(false)),
        ("konum", json!(i.konum)),
        ("optimizasyon", json!(a.hafif_mod)),
        ("shader", json!(i.shader)),
        ("sesliSohbet", json!(i.sesli_sohbet)),
        ("uzakGorus", json!(i.uzak_gorus)),
        ("yakinSes", json!(i.yakin_ses)),
        ("sesSadeceArkadas", json!(i.ses_sadece_arkadas)),
        ("arkadasBildirim", json!(i.arkadas_bildirim)),
        ("petSiniri", json!(i.pet_siniri.clamp(2, 24))),
        ("otomatikRam", json!(i.otomatik_ram)),
        ("ramGb", json!(ayarlar::etkin_ram(&a))),
        ("hizliDunya", json!(i.hizli_dunya)),
        ("akilliGorus", json!(i.akilli_gorus)),
        ("blokHizli", json!(i.blok_hizli)),
        ("arayuzHizli", json!(i.arayuz_hizli)),
        ("isikHizli", json!(i.isik_hizli)),
        ("nvidium", json!(i.nvidium)),
        ("sifreHatirla", json!(i.sifre_hatirla)),
        ("sifreSessiz", json!(i.sifre_sessiz)),
        ("kayit", json!(i.kayit)),
        ("arkaplanFps", json!(i.arkaplan_fps)),
        ("kenarliksiz", json!(i.kenarliksiz)),
        ("dusukSistem", json!(i.dusuk_sistem)),
        ("gucluSistem", json!(i.guclu_sistem)),
        ("akilliFps", json!(i.akilli_fps)),
        ("olcum", json!(i.olcum)),
        // Oyunun içinden de değiştirilebilir (KCZ Menü > Performans); değişiklik köprüyle hemen kaydedilir
        (
            "oyunAcilinca",
            json!(if a.launcher_uyusun {
                "kapat"
            } else if a.oyun_acilinca_gizle {
                "kucult"
            } else {
                "acik"
            }),
        ),
        ("dil", json!(if ["en", "az", "de"].contains(&a.dil.as_str()) { a.dil.as_str() } else { "tr" })),
        // ad: temanın adı (oyun içi menüdeki maskot ve süsler için), maskot: kapalıysa çizilmez
        ("tema", json!({ "zemin": zemin, "zemin2": zemin2, "vurgu": a.vurgu, "ad": tema_adi, "maskot": a.maskot })),
    ] {
        j[k] = v;
    }
    if let Some(k) = yol.parent() {
        let _ = std::fs::create_dir_all(k);
    }
    if let Ok(m) = serde_json::to_string_pretty(&j) {
        let _ = std::fs::write(&yol, m);
    }
}

/// Esc menüsü bulanıklığı: açıksa options.txt'ye menuBackgroundBlurriness:0 yazılır
/// Oyunun options.txt'sine launcher'ın akıcılık ayarlarını yazar (oyun açılmadan önce).
/// - Esc menüsünde bulanıklık kapalı: menü açılırken ekran kartı bir anda yorulmaz
/// - Alt-Tab'da durdurma kapalı: pencereden çıkınca Esc menüsü açılmaz, tek oyunculuda
///   dünya kaydı başlamaz; geri dönünce donma olmaz
pub fn bulaniklik_ayarla(a: &Ayarlar) {
    let mut istenen: Vec<(&str, &str)> = Vec::new();
    if a.istemci.bulaniklik_kapali {
        istenen.push(("menuBackgroundBlurriness:", "0"));
    }
    if a.istemci.alttab_durdurma_kapali {
        istenen.push(("pauseOnLostFocus:", "false"));
    }
    // Oyuncu durunca (AFK) Minecraft FPS'i 30'a, 10 dakika sonra 10'a düşürüyor: kapat.
    // Pencere arkadayken düşürmeyi zaten KCZ Client yapıyor.
    if a.istemci.acik {
        istenen.push(("inactivityFpsLimit:", "\"minimized\""));
    }
    let yol = oyun_klasoru().join("options.txt");
    let eski = std::fs::read_to_string(&yol).unwrap_or_default();
    let mut satirlar: Vec<String> = eski.lines().map(String::from).collect();
    let mut degisti = false;
    // Eski KCZ Client geçici FPS sınırını (15/30) kalıcı kaydedebiliyordu: bir kereliğine onar
    let isaret = oyun_klasoru().join("config").join(".kcz-fps-onarildi");
    if !isaret.exists() {
        if let Some(s) = satirlar.iter_mut().find(|s| s.starts_with("maxFps:")) {
            if matches!(s.as_str(), "maxFps:10" | "maxFps:15" | "maxFps:20" | "maxFps:30") {
                *s = "maxFps:260".into();
                degisti = true;
            }
        }
        let _ = std::fs::create_dir_all(isaret.parent().unwrap_or(&oyun_klasoru()));
        let _ = std::fs::write(&isaret, "1");
    }
    for (on, deger) in istenen {
        let yeni = format!("{on}{deger}");
        match satirlar.iter_mut().find(|s| s.starts_with(on)) {
            Some(s) if *s == yeni => {}
            Some(s) => {
                *s = yeni;
                degisti = true;
            }
            None => {
                satirlar.push(yeni);
                degisti = true;
            }
        }
    }
    if degisti {
        let _ = std::fs::write(&yol, satirlar.join("\n") + "\n");
    }
}

/// KCZ Client'ın oyun sonunda yazdığı performans ölçümü (config/kcz-oturum.json).
/// Sadece bu oyun açıldıktan sonra yazılmışsa döner (eski bir oturum gösterilmesin).
pub fn oturum_oku(baslangic_ms: u64) -> Option<Value> {
    let yol = oyun_klasoru().join("config").join("kcz-oturum.json");
    let j: Value = serde_json::from_str(&std::fs::read_to_string(yol).ok()?).ok()?;
    let bitis = j["bitis"].as_u64().unwrap_or(0);
    (bitis >= baslangic_ms).then_some(j)
}

/// Önceki oturum (karşılaştırma için): config/kcz-oturumlar.json'daki sondan ikinci kayıt
pub fn onceki_oturum() -> Option<Value> {
    let yol = oyun_klasoru().join("config").join("kcz-oturumlar.json");
    let j: Value = serde_json::from_str(&std::fs::read_to_string(yol).ok()?).ok()?;
    let l = j["liste"].as_array()?;
    if l.len() < 2 {
        return None;
    }
    l.get(l.len() - 2).cloned()
}

/// Oyun kapandıktan sonra: oyunun içinden yapılan değişiklikleri launcher ayarlarına al
pub fn ayar_geri_oku() {
    iris_geri_oku();
    let Some(j) = std::fs::read_to_string(ayar_dosyasi())
        .ok()
        .and_then(|m| serde_json::from_str::<Value>(&m).ok())
    else {
        return;
    };
    let a = ayarlar::getir();
    let mut i = serde_json::to_value(&a.istemci).unwrap_or(json!({}));
    let mut degisti = false;
    for k in [
        "zoom",
        "zoomKat",
        "zoomBaslangic",
        "fps",
        "ping",
        "tuslar",
        "koordinat",
        "zirh",
        "iksir",
        "cps",
        "eldeki",
        "okSayisi",
        "totem",
        "hiz",
        "saat",
        "surekliKos",
        "egilmeTut",
        "komutCarki",
        "konum",
        // "shader" burada yok: oyunda Iris menüsünden değişir, iris_geri_oku alır
        "sesliSohbet",
        "uzakGorus",
        "yakinSes",
        "sesSadeceArkadas",
        "arkadasBildirim",
        "kayit",
        "arkaplanFps",
        "kenarliksiz",
        "dusukSistem",
        "gucluSistem",
        "akilliFps",
        "petSiniri",
        "otomatikRam",
        "hizliDunya",
        "akilliGorus",
        "blokHizli",
        "arayuzHizli",
        "isikHizli",
        "nvidium",
    ] {
        if let Some(v) = j.get(k) {
            if i.get(k) != Some(v) && (v.is_boolean() || v.is_number() || v.is_string()) {
                i[k] = v.clone();
                degisti = true;
            }
        }
    }
    let mut yeni = json!({ "istemci": i });
    if let Some(o) = j["optimizasyon"].as_bool() {
        if o != a.hafif_mod {
            yeni["hafifMod"] = json!(o);
            degisti = true;
        }
    }
    if degisti {
        ayarlar::kaydet(&yeni);
        log("KCZ Client ayarları oyundan alındı.");
    }
}

/* ---------- Eklentiler ---------- */
/// Shader açıksa ve seçili paket shaderpacks klasöründe duruyorsa adı
fn secili_shader(i: &Istemci) -> Option<String> {
    if !i.shader {
        return None;
    }
    let p = i.shader_paketi.clone().filter(|p| !p.is_empty() && !p.contains("..") && !p.contains(['/', '\\']))?;
    oyun_klasoru().join("shaderpacks").join(&p).exists().then_some(p)
}

/// 0.0.99'un shader klasörü (Iris 1.11.7 + uyumsuz Sodium 0.9.3, oyun açılmıyordu)
fn eski_shader_klasorunu_sil() {
    let kok = crate::ortak::ana_klasor().join("modlar");
    if let Ok(d) = std::fs::read_dir(&kok) {
        for e in d.flatten() {
            if e.file_name().to_string_lossy().to_lowercase().starts_with("sunucu_kcz-eklenti-shader_") {
                let _ = std::fs::remove_dir_all(e.path());
            }
        }
    }
}

/// Bu açılışta Iris yüklendi mi (oyun kapanınca Iris'in ayarı geri okunsun diye)
static IRIS_OTURUMU: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

/// config/iris.properties: shader açık/kapalı ve hangi paket
fn iris_ayari(paket: Option<String>) {
    let yol = oyun_klasoru().join("config").join("iris.properties");
    let eski = std::fs::read_to_string(&yol).unwrap_or_default();
    let mut satirlar: Vec<String> = eski
        .lines()
        .filter(|s| !s.starts_with("enableShaders=") && !(paket.is_some() && s.starts_with("shaderPack=")))
        .map(String::from)
        .collect();
    satirlar.push(format!("enableShaders={}", paket.is_some()));
    if let Some(p) = paket {
        satirlar.push(format!("shaderPack={p}"));
    }
    if let Some(k) = yol.parent() {
        let _ = std::fs::create_dir_all(k);
    }
    let _ = std::fs::write(&yol, satirlar.join("\n") + "\n");
}

/// Oyunu açmadan önce: KCZ Client ve açık eklentilerin klasörlerini hazırlar
pub async fn klasorler_hazirla(mc: &str, tur: &str, a: &Ayarlar) -> Vec<PathBuf> {
    let mut k: Vec<PathBuf> = vec![];
    let i = &a.istemci;

    // Gömülü KCZ Client (yalnızca Fabric/Quilt) + istediği Fabric API
    if i.acik && mod_yukleyici_fabric(tur) {
        if let Some(jar) = jar_bul(mc) {
            let temel = if tur == "quilt" { "qvIfYCYJ" } else { "P7dR8mSH" };
            let klasor = performans::klasor_hazirla("kcz-istemci", vec![vec![temel]], mc, tur, Some("KCZ Client hazırlanıyor…")).await;
            let hedef = klasor.join("kcz-client.jar");
            let ayni = std::fs::read(&hedef).map(|b| b == jar).unwrap_or(false);
            if !ayni && std::fs::write(&hedef, jar).is_err() {
                log("KCZ Client yerleştirilemedi.");
            }
            k.push(klasor);
        }
    }

    // Shader: Iris (ve zorunlu istediği Sodium) arka planda kurulur. Sadece shader açıkken ve bir paket
    // seçiliyken yüklenir; kapalıyken Iris yoktur, Sodium ise ayrı ayarıyla (aşağıda) yüklenir.
    IRIS_OTURUMU.store(false, std::sync::atomic::Ordering::Relaxed);
    if let Some(paket) = secili_shader(i) {
        // Iris'in Quilt sürümü yok; Quilt Fabric modlarını çalıştırdığı için Fabric sürümü kurulur
        let iris_tur = if tur == "quilt" { "fabric" } else { tur };
        // 0.0.99'daki klasörde Iris ile uyumsuz en yeni Sodium vardı: yeni klasöre Iris'in istediği Sodium kurulur
        eski_shader_klasorunu_sil();
        let klasor = performans::klasor_hazirla("kcz-eklenti-iris", vec![vec!["iris"]], mc, iris_tur, Some("Shader hazırlanıyor (Iris)…")).await;
        let iris_var = std::fs::read_dir(&klasor)
            .map(|d| d.flatten().any(|e| e.file_name().to_string_lossy().to_lowercase().starts_with("iris")))
            .unwrap_or(false);
        if iris_var {
            iris_ayari(Some(paket));
            IRIS_OTURUMU.store(true, std::sync::atomic::Ordering::Relaxed);
            k.push(klasor);
        } else {
            log(format!("Iris {mc} ({tur}) için bulunamadı: oyun shader'sız açılıyor."));
        }
    }
    // Sodium: shader açıkken Iris'in istediği Sodium zaten geldi (en yenisi Iris ile uyumsuz olabilir)
    if a.sodium && mod_yukleyici_fabric(tur) && !IRIS_OTURUMU.load(std::sync::atomic::Ordering::Relaxed) {
        k.push(performans::sodium_hazirla(mc, tur, false).await);
    }
    // FPS modları (KCZ Menü > Performans > FPS ayarları). Bulunmayan sürümde kurulmaz (Modrinth'te yoksa atlanır).
    if mod_yukleyici_fabric(tur) {
        let mut g: Vec<Vec<&str>> = vec![];
        if i.blok_hizli {
            g.push(vec!["ebe"]);
        }
        if i.arayuz_hizli {
            g.push(vec!["exordium"]);
        }
        if i.isik_hizli {
            g.push(vec!["scalablelux"]);
        }
        if !g.is_empty() {
            k.push(performans::klasor_hazirla("kcz-eklenti-fps", g, mc, tur, Some("FPS modları hazırlanıyor…")).await);
        }
    } else if i.isik_hizli && tur == "neoforge" {
        k.push(performans::klasor_hazirla("kcz-eklenti-fps", vec![vec!["scalablelux"]], mc, tur, Some("FPS modları hazırlanıyor…")).await);
    }
    // Uzak görüş (Bobby): düşük sistemde yüklenmez
    if i.uzak_gorus && !i.dusuk_sistem {
        k.push(performans::klasor_hazirla("kcz-eklenti-uzak", vec![vec!["bobby"]], mc, tur, Some("Uzak görüş hazırlanıyor…")).await);
    }
    if i.sesli_sohbet {
        k.push(
            performans::klasor_hazirla(
                "kcz-eklenti-sesli",
                vec![vec!["simple-voice-chat"]],
                mc,
                tur,
                Some("Sesli sohbet hazırlanıyor…"),
            )
            .await,
        );
    }
    // Oyun kaydı: 26.x'te KCZ Client'ın kendi 3D tekrarı çalışır (ayrı mod yok, kapalıyken hiç yüklenmez).
    // Tekrarın olmadığı yerde (1.21.1, 1.20.1 ya da KCZ Client kapalıyken) eskisi gibi Flashback kurulur.
    if i.kayit && !tekrar_var(mc, tur, i) {
        k.push(
            performans::klasor_hazirla(
                "kcz-eklenti-kayit",
                vec![vec!["flashback"]],
                mc,
                tur,
                Some("Oyun kaydı hazırlanıyor…"),
            )
            .await,
        );
    }
    // Dünyana davet (e4mc): sadece dünya arkadaşlara açılınca çalışır. KCZ Menü > Arkadaşlar > Davet et
    // tek oyunculu dünyayı açar, e4mc'nin verdiği adres oyun kaydından okunup davetle gönderilir.
    if i.dunya_davet && i.acik && mod_yukleyici_fabric(tur) {
        k.push(performans::klasor_hazirla("kcz-eklenti-davet", vec![vec!["e4mc"]], mc, tur, Some("Dünyana davet hazırlanıyor…")).await);
    }
    k
}

/// Kaynak paketi kurulunca oyunda hemen açık gelsin: options.txt resourcePacks listesine eklenir
pub fn kaynak_paketini_ac(dosya: &str) {
    let yol = oyun_klasoru().join("options.txt");
    let eski = std::fs::read_to_string(&yol).unwrap_or_default();
    let mut satirlar: Vec<String> = eski.lines().map(String::from).collect();
    let girdi = format!("file/{dosya}");
    let mut liste: Vec<String> = satirlar
        .iter()
        .find(|s| s.starts_with("resourcePacks:"))
        .and_then(|s| serde_json::from_str::<Vec<String>>(&s["resourcePacks:".len()..]).ok())
        .unwrap_or_else(|| vec!["vanilla".into()]);
    if liste.contains(&girdi) {
        return;
    }
    // Listenin sonundaki paket en üstte uygulanır
    liste.push(girdi);
    let yeni = format!("resourcePacks:{}", serde_json::to_string(&liste).unwrap_or_default());
    match satirlar.iter_mut().find(|s| s.starts_with("resourcePacks:")) {
        Some(s) => *s = yeni,
        None => satirlar.push(yeni),
    }
    let _ = std::fs::write(&yol, satirlar.join("\n") + "\n");
}

/// Shader indirilince hemen seçilir ve açılır (bir sonraki açılışta Iris ile gelir)
pub fn shaderi_sec(dosya: &str) {
    let mut a = ayarlar::getir();
    a.istemci.shader_paketi = Some(dosya.to_string());
    a.istemci.shader = true;
    ayarlar::kaydet(&json!({ "istemci": a.istemci }));
}

/// Oyun kapanınca: oyunda Iris menüsünden (O tuşu) değiştirilen shader ya da kapatma launcher'a geçer
fn iris_geri_oku() {
    if !IRIS_OTURUMU.swap(false, std::sync::atomic::Ordering::Relaxed) {
        return;
    }
    let Ok(m) = std::fs::read_to_string(oyun_klasoru().join("config").join("iris.properties")) else { return };
    let deger = |k: &str| m.lines().find_map(|s| s.strip_prefix(k).map(|v| v.trim().to_string()));
    let mut a = ayarlar::getir();
    let mut degisti = false;
    if let Some(acik) = deger("enableShaders=").map(|v| v == "true") {
        if acik != a.istemci.shader {
            a.istemci.shader = acik;
            degisti = true;
        }
    }
    if let Some(p) = deger("shaderPack=").filter(|p| !p.is_empty() && oyun_klasoru().join("shaderpacks").join(p).exists()) {
        if a.istemci.shader_paketi.as_deref() != Some(p.as_str()) {
            a.istemci.shader_paketi = Some(p);
            degisti = true;
        }
    }
    if degisti {
        ayarlar::kaydet(&json!({ "istemci": a.istemci }));
        log("Shader seçimi oyundan alındı.");
    }
}
