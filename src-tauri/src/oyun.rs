// Oyunu hazırlayıp başlatan kısım:
// 1) Seçili sürüm yüklü değilse önce onu yükler
// 2) O sürümün istediği Java'yı yoksa indirir
// 3) Mod yükleyiciyi (Fabric, Quilt, Forge, NeoForge) hazırlar, modları yerleştirir
// 4) Sürüm bilgisinden komut satırını kurup oyunu açar
use crate::ayarlar::Ayarlar;
use crate::hesap::Oturum;
use crate::ortak::*;
use crate::surumler::{self, ilerleme, kural_uygun};
use crate::yukleyici::{self, Ek};
use crate::{istemci, java, modlar, performans, yedek};
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use tokio::io::{AsyncBufReadExt, BufReader};

/// Hazırlık sürüyor mu (oyun başlatma ya da sürüm yükleme: aynı anda tek hazırlık)
static MESGUL: AtomicBool = AtomicBool::new(false);

/// İlk oyunun açılış bilgisi: "+ Bir oyun daha aç" aynı profil, sürüm ve modlarla açar
#[derive(Clone)]
pub struct Sablon {
    pub ayarlar: Ayarlar,
    pub hedef_sunucu: Option<String>,
    pub mod_sunucusu: Option<String>,
    pub modsuz: bool,
}

/// Açık oyunlar. Hepsi aynı oyun klasöründe (ilk oyunun profili); güç planı ve mod paketi oturumu
/// son oyun kapanınca biter.
struct AcikOyunlar {
    adet: usize,
    sablon: Sablon,
    dizin: PathBuf,
    paket: Option<String>,
    guc: bool,
    /// Açık oyunların hesapları (kimlik, ad). Aynı hesap ikinci kez açılınca sunucuya kendiliğinden
    /// bağlanılmaz; arayüz "oyunda" diye gösterir.
    hesaplar: Vec<(String, String)>,
}

static ACIK: std::sync::LazyLock<std::sync::Mutex<Option<AcikOyunlar>>> = std::sync::LazyLock::new(|| std::sync::Mutex::new(None));

/// Oyun açık ya da bir hazırlık sürüyor (mod güncelleme, onarım gibi işler beklemeli)
pub fn mesgul_mu() -> bool {
    MESGUL.load(Ordering::SeqCst) || acik_oyun_sayisi() > 0
}

pub fn acik_oyun_sayisi() -> usize {
    ACIK.lock().unwrap().as_ref().map_or(0, |a| a.adet)
}

/// Açık oyunların hesap adları (aynı hesap iki kez açıksa iki kez)
pub fn acik_hesaplar() -> Vec<String> {
    ACIK.lock().unwrap().as_ref().map_or(vec![], |a| a.hesaplar.iter().map(|(_, ad)| ad.clone()).collect())
}

/// Bu hesapla açık bir oyun varsa, açılırken bağlandığı sunucu (KCZ AFK aynı hesapla aynı sunucuya girmesin)
pub fn hesabin_sunucusu(hesap_uuid: &str) -> Option<String> {
    let g = ACIK.lock().unwrap();
    let a = g.as_ref()?;
    if a.hesaplar.iter().any(|(h, _)| h == hesap_uuid) {
        a.sablon.hedef_sunucu.clone()
    } else {
        None
    }
}

/// "+ Bir oyun daha aç": açık oyunun açılış bilgisi (oyun yoksa None). İkinci oyuna daha az bellek
/// (yarısı; en az 4 GB, ilkinden fazla değil). Aynı hesap zaten açıksa sunucuya kendiliğinden bağlanmaz
/// (sunucu "başka yerden girildi" diye ilkini atardı).
pub fn ek_oyun_sablonu(hesap_uuid: &str) -> Option<Sablon> {
    let g = ACIK.lock().unwrap();
    let a = g.as_ref()?;
    let mut s = a.sablon.clone();
    if a.hesaplar.iter().any(|(h, _)| h == hesap_uuid) {
        s.hedef_sunucu = None;
    }
    s.ayarlar.ram = (s.ayarlar.ram / 2).max(4).min(s.ayarlar.ram);
    Some(s)
}

/// Meşgul işaretini işlem bitince (hata olsa bile) kaldıran yardımcı
struct MesgulKilidi;
impl MesgulKilidi {
    /// Sürüm yükleme gibi işler: hazırlık yokken ve oyun kapalıyken
    fn al() -> Sonuc<Self> {
        if MESGUL.swap(true, Ordering::SeqCst) {
            return Err("Şu an başka bir işlem sürüyor.".into());
        }
        let k = MesgulKilidi;
        if acik_oyun_sayisi() > 0 {
            return Err("Oyun açıkken yapılamaz.".into());
        }
        Ok(k)
    }
    /// Oyun başlatma: normal açılış oyun yokken, ikinci oyun (ek) bir oyun açıkken
    fn oyun_icin(ek: bool) -> Sonuc<Self> {
        if MESGUL.swap(true, Ordering::SeqCst) {
            return Err("Şu an başka bir işlem sürüyor.".into());
        }
        let k = MesgulKilidi;
        let n = acik_oyun_sayisi();
        if ek && n == 0 {
            return Err("Açık oyun kalmadı; Oyna ile aç.".into());
        }
        if !ek && n > 0 {
            return Err("Oyun zaten açık. Bir tane daha açmak için \"+ Bir oyun daha aç\".".into());
        }
        Ok(k)
    }
}
impl Drop for MesgulKilidi {
    fn drop(&mut self) {
        MESGUL.store(false, Ordering::SeqCst);
    }
}

pub(crate) async fn surum_ve_java(id: &str) -> Sonuc<(Value, PathBuf)> {
    let json = surumler::hazirla(id).await?;
    let java = java::hazirla(surumler::java_surumu(&json), id).await?;
    Ok((json, java))
}

/// Sadece yükle (Sürümler sayfasındaki "Yükle" butonu)
pub async fn surum_yukle(id: &str) -> Sonuc<()> {
    let _k = MesgulKilidi::al()?;
    surum_ve_java(id).await?;
    crate::oyun_durumu(json!({ "tur": "yuklendi", "surum": id }));
    Ok(())
}

/* ---------- Kütüphaneler ve sınıf yolu ---------- */
/// "grup:ad:sürüm[:sınıf]" -> aynı kütüphaneyi tanımak için "grup:ad[:sınıf]"
pub(crate) fn kutuphane_anahtari(ad: &str) -> String {
    let p: Vec<&str> = ad.split('@').next().unwrap_or("").split(':').collect();
    match p.len() {
        0..=2 => ad.to_string(),
        3 => format!("{}:{}", p[0], p[1]),
        _ => format!("{}:{}:{}", p[0], p[1], p[3]),
    }
}

pub(crate) fn kutuphane_yolu(l: &Value, kok: &Path) -> Option<PathBuf> {
    if let Some(y) = l["downloads"]["artifact"]["path"].as_str() {
        return Some(kok.join(y));
    }
    if l["downloads"].get("artifact").is_none() && l["downloads"].get("classifiers").is_some() {
        return None; // sadece natives içeren eski kütüphane
    }
    maven_yolu(&metin(l, "name")).map(|y| kok.join(y))
}

fn natives_mi(l: &Value) -> bool {
    let ad = metin(l, "name");
    let os = os_adi();
    let os = if os == "osx" { "macos" } else { os };
    ad.contains(&format!(":natives-{os}")) && !ad.contains("-x86") && !ad.contains("-arm64") && !ad.contains("-arm32")
}

/// Dll dosyalarını natives klasörüne çıkarır (eski ve yeni sürümler için)
pub(crate) fn natives_cikar(kutuphaneler: &[Value], kok: &Path, hedef: &Path) {
    let _ = std::fs::create_dir_all(hedef);
    let mut jarlar: Vec<PathBuf> = vec![];
    for l in kutuphaneler {
        if !kural_uygun(l.get("rules"), &surumler::ozellik_yok) {
            continue;
        }
        if let (Some(n), Some(c)) = (l["natives"][os_adi()].as_str(), l["downloads"].get("classifiers")) {
            let sinif = n.replace("${arch}", "64");
            if let Some(y) = c[&sinif]["path"].as_str() {
                jarlar.push(kok.join(y));
            }
        } else if natives_mi(l) {
            if let Some(y) = kutuphane_yolu(l, kok) {
                jarlar.push(y);
            }
        }
    }
    for jar in jarlar {
        let Ok(f) = std::fs::File::open(&jar) else { continue };
        let Ok(mut z) = zip::ZipArchive::new(f) else { continue };
        for i in 0..z.len() {
            let Ok(mut g) = z.by_index(i) else { continue };
            let ad = g.name().to_string();
            if g.is_dir() || ad.starts_with("META-INF") || !(ad.ends_with(".dll") || ad.ends_with(".so") || ad.ends_with(".dylib")) {
                continue;
            }
            let dosya = Path::new(&ad).file_name().map(|x| x.to_owned());
            let Some(dosya) = dosya else { continue };
            let yol = hedef.join(dosya);
            if yol.exists() {
                continue;
            }
            if let Ok(mut c) = std::fs::File::create(&yol) {
                let _ = std::io::copy(&mut g, &mut c);
            }
        }
    }
}

/// Oyun çıktısındaki e4mc adresi ("Domain assigned: kelime-kelime.de.e4mc.link"). Oyun konsola XML yazar
/// (`<log4j:Message><![CDATA[Domain assigned: ...]]></log4j:Message>`): adres, adreste olabilecek
/// karakterler bitince biter.
pub fn e4mc_adresi(satir: &str) -> Option<String> {
    const ADRES: &str = "Domain assigned: ";
    let i = satir.find(ADRES)?;
    let adres: String = satir[i + ADRES.len()..]
        .trim_start()
        .chars()
        .take_while(|c| c.is_ascii_alphanumeric() || ".-:".contains(*c))
        .collect();
    (!adres.is_empty()).then_some(adres)
}

/* ---------- Argümanlar ---------- */
pub(crate) fn argumanlari_topla(liste: &Value, ozellik: &dyn Fn(&str) -> bool, cikti: &mut Vec<String>) {
    for a in liste.as_array().cloned().unwrap_or_default() {
        if let Some(s) = a.as_str() {
            cikti.push(s.to_string());
        } else if a.is_object() && kural_uygun(a.get("rules"), ozellik) {
            match &a["value"] {
                Value::String(s) => cikti.push(s.clone()),
                Value::Array(d) => cikti.extend(d.iter().filter_map(|x| x.as_str().map(String::from))),
                _ => {}
            }
        }
    }
}

pub(crate) fn degistir(s: &str, d: &HashMap<&str, String>) -> String {
    let mut sonuc = s.to_string();
    for (k, v) in d {
        let anahtar = format!("${{{k}}}");
        if sonuc.contains(&anahtar) {
            sonuc = sonuc.replace(&anahtar, v);
        }
    }
    sonuc
}

fn adres_ayir(adres: &str) -> (String, String) {
    let a = adres.trim();
    if let Some(i) = a.rfind(':') {
        if a.find(':') == Some(i) {
            return (a[..i].to_string(), a[i + 1..].to_string());
        }
    }
    (a.to_string(), "25565".to_string())
}

/* ---------- Başlatma ---------- */
pub struct Acilis {
    pub ayarlar: Ayarlar,
    pub hedef_sunucu: Option<String>,
    pub mod_sunucusu: Option<String>,
    pub yetki: Oturum,
    /// "Onar > Modsuz dene": hiçbir mod olmadan (KCZ Client ve performans modları dahil) saf vanilla açılır
    pub modsuz: bool,
    /// "+ Bir oyun daha aç": açık oyunun klasörü ve modlarıyla ikinci oyun. Ortak dosyalara (modlar,
    /// KCZ ayarları, güç planı, yedek) dokunmaz; sesli sohbet ve ölçüm ilk oyunda kalır.
    pub ek: bool,
}

/* ---------- Açılış süresi ölçümü ----------
   "Oyna"dan oyunun ilk log satırına ve ana menüye kadar geçen süre, hazırlığın her adımıyla birlikte
   kayda ve kullanıcı klasöründeki acilis-sureleri.json'a (son 30 açılış) yazılır. */
struct Kronometre {
    bas: std::time::Instant,
    son: std::time::Instant,
    adimlar: Vec<(&'static str, u128)>,
}

impl Kronometre {
    fn yeni() -> Self {
        let s = std::time::Instant::now();
        Kronometre { bas: s, son: s, adimlar: vec![] }
    }
    fn adim(&mut self, ad: &'static str) {
        let s = std::time::Instant::now();
        self.adimlar.push((ad, (s - self.son).as_millis()));
        self.son = s;
    }
}

struct AcilisOlcumu {
    bas: std::time::Instant,
    surum: String,
    yukleyici: String,
    mod_sayisi: usize,
    adimlar: Vec<(&'static str, u128)>,
    hazirlik_ms: u128,
    ilk_log_ms: Option<u128>,
    menu_ms: Option<u128>,
    yazildi: bool,
}

/// Ölçümü bir kez kayda ve dosyaya yazar (menü açılınca ya da oyun menüye varmadan kapanınca)
fn olcumu_yaz(o: &mut AcilisOlcumu) {
    if o.yazildi {
        return;
    }
    o.yazildi = true;
    let sn = |ms: u128| format!("{:.1} sn", ms as f64 / 1000.0);
    let adimlar = o.adimlar.iter().map(|(a, ms)| format!("{a} {}", sn(*ms))).collect::<Vec<_>>().join(", ");
    log(format!(
        "Açılış süresi: hazırlık {} ({adimlar}); ilk log {}; ana menü {}",
        sn(o.hazirlik_ms),
        o.ilk_log_ms.map(sn).unwrap_or_else(|| "-".into()),
        o.menu_ms.map(sn).unwrap_or_else(|| "menüye varmadı".into())
    ));
    let yol = kullanici_klasoru().join("acilis-sureleri.json");
    let mut liste: Vec<Value> = std::fs::read_to_string(&yol)
        .ok()
        .and_then(|m| serde_json::from_str(&m).ok())
        .unwrap_or_default();
    let adim_json: serde_json::Map<String, Value> = o.adimlar.iter().map(|(a, ms)| (a.to_string(), json!(*ms as u64))).collect();
    liste.push(json!({
        "zaman": chrono::Local::now().to_rfc3339(), "surum": o.surum, "yukleyici": o.yukleyici, "mod": o.mod_sayisi,
        "hazirlik_ms": o.hazirlik_ms as u64, "adimlar": adim_json,
        "ilk_log_ms": o.ilk_log_ms.map(|x| x as u64), "menu_ms": o.menu_ms.map(|x| x as u64)
    }));
    let fazla = liste.len().saturating_sub(30);
    liste.drain(..fazla);
    let _ = std::fs::write(&yol, serde_json::to_string_pretty(&liste).unwrap_or_default());
}

/// Mod paketi açılışında oyunun klasörünü paketin kendi klasörüne çevirir (ayarları, dünyaları ayrı).
/// Açılış yarıda kalırsa (hata) geri alınır; oyun açıldıysa oyun kapanınca geri alınır.
struct PaketDizini(Option<String>);
impl PaketDizini {
    fn kur(a: &Acilis) -> Self {
        let pid = a
            .mod_sunucusu
            .as_deref()
            .and_then(|s| s.strip_prefix("profil:"))
            .filter(|pid| a.ayarlar.profiller.iter().any(|p| p.id == *pid && p.paket.is_some()))
            .map(String::from);
        paket_dizini_ayarla(pid.as_deref().map(crate::modpaket::oyun_dizini_hazirla));
        PaketDizini(pid)
    }
    /// Oyun açıldı: klasör oyun kapanınca geri alınacak
    fn birak(mut self) -> Option<String> {
        self.0.take()
    }
}
impl Drop for PaketDizini {
    fn drop(&mut self) {
        if self.0.is_some() {
            paket_dizini_ayarla(None);
        }
    }
}

pub async fn baslat(a: Acilis) -> Sonuc<()> {
    let kilit = MesgulKilidi::oyun_icin(a.ek)?;
    let mut kr = Kronometre::yeni();
    let id = a.ayarlar.mc_surum.clone();
    // Sürümler, kütüphaneler, sesler: ortak. Oyunun klasörü (gameDir): mod paketindeyse paketin kendisi.
    // İkinci oyun: açık oyunun klasörü (mod paketi oturumu dahil, yeniden hazırlanmaz)
    let kok = kurulum_klasoru();
    let kutuphane_kok = kok.join("libraries");
    let acik_dizin = if a.ek { ACIK.lock().unwrap().as_ref().map(|x| (x.dizin.clone(), x.paket.clone())) } else { None };
    if a.ek && acik_dizin.is_none() {
        return Err("Açık oyun kalmadı; Oyna ile aç.".into());
    }
    let paket_dizini = if a.ek { None } else { Some(PaketDizini::kur(&a)) };
    let oyun_dizini = match &acik_dizin {
        Some((d, _)) => d.clone(),
        None => oyun_klasoru(),
    };
    if a.ek {
        log(format!("Bir oyun daha açılıyor: {} ({} GB bellek)", a.yetki.ad, a.ayarlar.ram));
    }

    let (vanilla, java) = surum_ve_java(&id).await?;
    kr.adim("Sürüm ve Java");
    let hafif = a.ayarlar.hafif_mod && !a.modsuz;
    let mut tur = if a.modsuz { "vanilla".to_string() } else { a.ayarlar.yukleyici.clone() };
    if a.modsuz {
        log("Modsuz deneme: oyun hiçbir mod olmadan (vanilla) açılıyor.");
    }
    // Vanilla'da KCZ Optimizasyon / KCZ Client: oyun sadece bunlarla Fabric üzerinden açılır
    let kullanici_modlari = tur != "vanilla";
    if !a.modsuz && (hafif || istemci::fabric_gerekli(&a.ayarlar, &id)) && tur == "vanilla" {
        tur = "fabric".into();
    }
    let ek = if tur == "vanilla" {
        None
    } else {
        yukleyici::hazirla(&tur, &id).await
    };
    kr.adim("Mod yükleyici");

    // Modları onar ve oyunun mods klasörüne yerleştir (ikinci oyunda modlar zaten yerinde: ilk oyun
    // kullanırken mods klasörüne dokunulmaz)
    if ek.is_some() && kullanici_modlari && !a.ek {
        match modlar::onar(&id, &tur, a.mod_sunucusu.as_deref()).await {
            Ok(k) if !k.is_empty() => log(format!("Eksik olduğu için kuruldu: {}", k.join(", "))),
            Err(h) => log(format!("Mod onarımı yapılamadı: {h}")),
            _ => {}
        }
    }
    kr.adim("Mod kontrolü");
    let etkin = if ek.is_some() { tur.as_str() } else { "vanilla" };
    let mut ek_klasorler: Vec<PathBuf> = vec![];
    if ek.is_some() && !a.ek {
        ek_klasorler.extend(istemci::klasorler_hazirla(&id, &tur, &a.ayarlar).await);
        if hafif {
            ek_klasorler.push(performans::modlari_hazirla(&id, &tur, false).await);
        }
    }
    kr.adim("KCZ ve eklentiler");
    // İkinci oyun KCZ ayarlarını yazmaz: ilk oyunda oyunun içinden yapılan değişiklikler ezilmesin
    if !a.ek {
        istemci::ayar_yaz(&a.ayarlar);
        istemci::bulaniklik_ayarla(&a.ayarlar);
    }
    // İsimle hesap: Dolap'ta seçilen (ya da aynı isimli oyuncunun) skini KCZ Client oyunda giydirir
    crate::skin::oyun_icin_yaz(&oyun_dizini, &a.yetki.ad, a.yetki.erisim.is_empty()).await;
    if a.ayarlar.dunya_yedek && !a.ek {
        yedek::gerekirse(format!("{id}|{etkin}"), id.clone()).await;
    }
    kr.adim("Ayarlar ve yedek");
    if !a.ek {
        performans::eski_mipmap_duzelt(&oyun_dizini, &a.ayarlar.performans_seviye);
    }
    let n = if a.ek { 0 } else { modlar::esitle(etkin, &id, a.mod_sunucusu.as_deref(), kullanici_modlari, &ek_klasorler) };
    if n > 0 {
        log(format!("{n} mod etkin."));
        performans::sodium_ekrani(&oyun_dizini);
    }
    kr.adim("Modları yerleştirme");
    ilerleme(&id, 100, if a.modsuz { "Modsuz başlatılıyor…" } else { "Oyun başlatılıyor…" });

    // Çocuk (Fabric/Forge) ve ebeveyn (vanilla) sürüm bilgisi
    let (cocuk, forge) = match &ek {
        Some(Ek::Profil(p)) => (Some(p.clone()), None),
        Some(Ek::Forge {
            json,
            kurulum,
            sarmalayici,
        }) => (Some(json.clone()), Some((kurulum.clone(), sarmalayici.clone()))),
        None => (None, None),
    };
    let surum_adi = cocuk
        .as_ref()
        .map(|c| metin(c, "id"))
        .filter(|x| !x.is_empty())
        .unwrap_or_else(|| id.clone());

    // Kütüphaneler: önce çocuğunkiler (aynı kütüphanenin yeni sürümü kazanır)
    let mut tum: Vec<Value> = vec![];
    if let Some(c) = &cocuk {
        tum.extend(c["libraries"].as_array().cloned().unwrap_or_default());
    }
    tum.extend(vanilla["libraries"].as_array().cloned().unwrap_or_default());
    let mut gorulen = HashSet::new();
    let mut sinif_yolu: Vec<String> = vec![];
    if let Some((_, s)) = &forge {
        sinif_yolu.push(s.display().to_string());
    }
    for l in &tum {
        if !kural_uygun(l.get("rules"), &surumler::ozellik_yok) {
            continue;
        }
        if l.get("natives").is_some() {
            continue;
        }
        if !gorulen.insert(kutuphane_anahtari(&metin(l, "name"))) {
            continue;
        }
        if let Some(y) = kutuphane_yolu(l, &kutuphane_kok) {
            let s = y.display().to_string();
            if !sinif_yolu.contains(&s) {
                sinif_yolu.push(s);
            }
        }
    }
    sinif_yolu.push(surumler::istemci_jar(&id).display().to_string());

    let natives = kok.join("natives").join(&id);
    {
        let (t, k, n) = (tum.clone(), kutuphane_kok.clone(), natives.clone());
        tokio::task::spawn_blocking(move || natives_cikar(&t, &k, &n)).await.h()?;
    }
    kr.adim("Kütüphaneler");

    // Asset klasörü (çok eski sürümler için sanal klasör)
    let indeks_id = metin(&vanilla["assetIndex"], "id");
    let assets = kok.join("assets");
    let oyun_assets = {
        let yol = assets.join("indexes").join(format!("{indeks_id}.json"));
        let indeks: Value = std::fs::read_to_string(&yol)
            .ok()
            .and_then(|m| serde_json::from_str(&m).ok())
            .unwrap_or(Value::Null);
        if indeks["map_to_resources"].as_bool().unwrap_or(false) {
            kok.join("resources")
        } else if indeks["virtual"].as_bool().unwrap_or(false) {
            assets.join("virtual").join(&indeks_id)
        } else {
            assets.clone()
        }
    };

    // Direkt sunucuya bağlanma: yeni sürümlerde --quickPlayMultiplayer, eskilerde --server/--port
    let hizli_destek = vanilla["arguments"]["game"].to_string().contains("quickPlayMultiplayer");
    let hedef = a.hedef_sunucu.clone().filter(|h| !h.trim().is_empty());
    let hizli = hedef.is_some() && hizli_destek;
    let ozellik = move |f: &str| f == "is_quick_play_multiplayer" && hizli;

    let mut jvm: Vec<String> = vec![format!("-Xmx{}G", a.ayarlar.ram), format!("-Xms{}G", a.ayarlar.ram.min(2))];
    // Java 25 hızlandırmaları ("Onar > Modsuz dene"de kapalı: en güvenli hali)
    let java_ana = surumler::java_surumu(&vanilla);
    let yeni = a.ayarlar.java_yeni && !a.modsuz;
    if a.ayarlar.java_ayar {
        jvm.extend(performans::java_bayraklari(java_ana, a.ayarlar.ram, yeni));
    }
    // Sıkıştırılmış nesne başlıkları (Java 25): oyunun belleği ~%10-20 azalır, bellek temizliği seyrekleşir
    if yeni && java_ana >= 25 {
        jvm.push("-XX:+UseCompactObjectHeaders".into());
    }
    let yeni_kullanildi = yeni && (java_ana >= 25 || (a.ayarlar.java_ayar && performans::zgc_uygun(java_ana, a.ayarlar.ram, yeni)));
    let mut oyun_arg: Vec<String> = vec![];
    if vanilla["arguments"].is_object() {
        argumanlari_topla(&vanilla["arguments"]["jvm"], &ozellik, &mut jvm);
        if let Some(c) = &cocuk {
            argumanlari_topla(&c["arguments"]["jvm"], &ozellik, &mut jvm);
        }
        argumanlari_topla(&vanilla["arguments"]["game"], &ozellik, &mut oyun_arg);
        if let Some(c) = &cocuk {
            argumanlari_topla(&c["arguments"]["game"], &ozellik, &mut oyun_arg);
        }
    } else {
        jvm.push("-Djava.library.path=${natives_directory}".into());
        jvm.push("-cp".into());
        jvm.push("${classpath}".into());
        let eski = cocuk
            .as_ref()
            .and_then(|c| c["minecraftArguments"].as_str())
            .or_else(|| vanilla["minecraftArguments"].as_str())
            .unwrap_or("");
        oyun_arg.extend(eski.split_whitespace().map(String::from));
    }
    // Log ayarı (log4j güvenlik düzeltmesi dahil)
    if let Some(f) = vanilla["logging"]["client"].get("file") {
        let yol = assets.join("log_configs").join(metin(f, "id"));
        let arg = metin(&vanilla["logging"]["client"], "argument");
        if yol.exists() && !arg.is_empty() {
            jvm.push(arg.replace("${path}", &yol.display().to_string()));
        }
    }
    jvm.push("-Dminecraft.launcher.brand=kcz-launcher".into());
    jvm.push(format!("-Dminecraft.launcher.version={}", env!("KCZ_SURUM")));
    // KCZ Client: ikinci oyunda sesli sohbet ve ölçüm kapalı (ortak dosyalara iki oyun birden yazmasın)
    if a.ek {
        jvm.push("-Dkcz.ekOyun=true".into());
    }
    // Hızlı açılış: Java sınıf paylaşım arşivi (CDS). İlk açılışta oyun kapanırken oluşur, sonraki açılışlarda
    // sınıflar hazır yüklenir; sınıf yolu değişirse (sürüm/kütüphane) Java arşivi kendisi yeniler.
    // Sadece Java 19+: eski Java'lar bu seçeneği tanımaz ve hiç açılmaz.
    // Java 25 AOT önbelleği (0.0.95) kaldırıldı: oyun kapanınca Java pencere olmadan dakikalarca
    // (4 GB bellek, yoğun işlemci) önbellek oluşturuyordu; o sırada tekrar OYNA'ya basılınca oyun çok geç açılıyordu.
    // Kalan dosyalar (yüzlerce MB) bir kere silinir.
    let aot = ana_klasor().join("aot");
    if aot.exists() {
        let _ = std::fs::remove_dir_all(&aot);
    }
    // CDS arşivi sadece G1 ve normal nesne başlıklarıyla. ZGC ya da compact headers açıkken (eski G1 ile oluşmuş)
    // arşiv Java'yı açılışta ~2 dakika uğraştırıyor (ölçüldü: Fabric'in ilk satırı 0,8 sn → 130 sn).
    // Bu bayraklarla CDS'siz açılış zaten 0,8 sn.
    // İkinci oyun arşive dokunmaz: ilk oyun açıkken iki Java aynı arşivi yeniden yazmaya kalkmasın
    let cds_uygun = !a.ek && !jvm.iter().any(|x| x == "-XX:+UseZGC" || x == "-XX:+UseCompactObjectHeaders");
    if java_ana >= 19 && cds_uygun {
        let cds = ana_klasor().join("cds");
        if std::fs::create_dir_all(&cds).is_ok() {
            let ad: String = surum_adi
                .chars()
                .map(|c| if c.is_ascii_alphanumeric() || "._-".contains(c) { c } else { '_' })
                .collect();
            jvm.push("-XX:+AutoCreateSharedArchive".into());
            jvm.push(format!("-XX:SharedArchiveFile={}", cds.join(format!("{ad}.jsa")).display()));
        }
    }

    let mut ana_sinif = cocuk
        .as_ref()
        .map(|c| metin(c, "mainClass"))
        .filter(|x| !x.is_empty())
        .unwrap_or_else(|| metin(&vanilla, "mainClass"));
    if let Some((kurulum, _)) = &forge {
        jvm.push(format!("-Dforgewrapper.librariesDir={}", kutuphane_kok.display()));
        jvm.push(format!("-Dforgewrapper.installer={}", kurulum.display()));
        jvm.push(format!("-Dforgewrapper.minecraft={}", surumler::istemci_jar(&id).display()));
        ana_sinif = "io.github.zekerzhayard.forgewrapper.installer.Main".into();
    }
    if let (Some(h), false) = (&hedef, hizli) {
        let (host, port) = adres_ayir(h);
        oyun_arg.extend(["--server".to_string(), host, "--port".to_string(), port]);
    }

    let mut d: HashMap<&str, String> = HashMap::new();
    d.insert("auth_player_name", a.yetki.ad.clone());
    d.insert("version_name", surum_adi.clone());
    d.insert("game_directory", oyun_dizini.display().to_string());
    d.insert("assets_root", assets.display().to_string());
    d.insert("game_assets", oyun_assets.display().to_string());
    d.insert("assets_index_name", indeks_id.clone());
    d.insert("auth_uuid", a.yetki.uuid.clone());
    d.insert("auth_access_token", a.yetki.erisim.clone());
    d.insert("auth_session", a.yetki.erisim.clone());
    d.insert("clientid", String::new());
    d.insert("auth_xuid", String::new());
    d.insert("user_type", "msa".into());
    d.insert("user_properties", "{}".into());
    d.insert("version_type", {
        let t = metin(&vanilla, "type");
        if t.is_empty() {
            "release".into()
        } else {
            t
        }
    });
    d.insert("natives_directory", natives.display().to_string());
    d.insert("launcher_name", "kcz-launcher".into());
    d.insert("launcher_version", env!("KCZ_SURUM").into());
    d.insert("classpath", sinif_yolu.join(yol_ayirici()));
    d.insert("classpath_separator", yol_ayirici().into());
    d.insert("library_directory", kutuphane_kok.display().to_string());
    d.insert("quickPlayMultiplayer", hedef.clone().unwrap_or_default());

    let mut argumanlar: Vec<String> = jvm.iter().map(|x| degistir(x, &d)).collect();
    argumanlar.push(ana_sinif);
    argumanlar.extend(oyun_arg.iter().map(|x| degistir(x, &d)));

    // Erişim anahtarı kayda yazılmasın
    let gosterilen: Vec<String> = argumanlar
        .iter()
        .map(|x| if x == &a.yetki.erisim { "********".to_string() } else { x.clone() })
        .collect();
    log(format!("Başlatılıyor: {} {}", java.display(), gosterilen.join(" ")));

    if a.ayarlar.ekran_karti {
        let j = java.clone();
        let _ = tokio::task::spawn_blocking(move || performans::ekran_karti_tercihi(&j)).await;
    }
    // Güç planı ilk oyunla açılır, son oyun kapanınca geri alınır
    let guc = a.ayarlar.guc_plani && !a.ek;
    if guc {
        let _ = tokio::task::spawn_blocking(performans::guc_plani_ac).await;
    }

    if !a.ek {
        crate::isit::listeyi_yaz(&sinif_yolu, &java, &oyun_dizini.join("mods"));
    }

    let mut komut = tokio::process::Command::new(&java);
    if a.ayarlar.ekran_karti {
        for (k, v) in performans::ekran_karti_ortami() {
            komut.env(k, v);
        }
    }
    komut
        .args(&argumanlar)
        .current_dir(&oyun_dizini)
        .stdout(std::process::Stdio::piped())
        .stderr(std::process::Stdio::piped());
    #[cfg(windows)]
    komut.creation_flags(PENCERESIZ);
    let mut surec = match komut.spawn() {
        Ok(s) => s,
        Err(e) => {
            if guc {
                performans::guc_plani_geri();
            }
            return Err(format!("Oyun başlatılamadı: {e}"));
        }
    };
    if a.ayarlar.oncelik {
        if let Some(pid) = surec.id() {
            performans::oncelik_ver(pid);
        }
    }
    if let Some(pid) = surec.id() {
        crate::cekirdek::oyuna_uygula(pid, a.ayarlar.guclu_cekirdek);
        // Klip kaydı sadece (ilk) oyunun sesini alsın
        if !a.ek {
            crate::klip::OYUN_PID.store(pid, Ordering::SeqCst);
        }
    }
    let baslangic = std::time::Instant::now();

    let stdout = surec.stdout.take();
    let stderr = surec.stderr.take();
    // Açık oyunlara ekle (hazırlık işareti kalkmadan: arada "oyun yok" görünmesin)
    {
        let paket_pid = match (paket_dizini, &acik_dizin) {
            (Some(p), _) => p.birak(),
            (None, Some((_, p))) => p.clone(),
            _ => None,
        };
        let mut g = ACIK.lock().unwrap();
        match g.as_mut() {
            Some(x) => {
                x.adet += 1;
                x.hesaplar.push((a.yetki.uuid.clone(), a.yetki.ad.clone()));
            }
            None => {
                *g = Some(AcikOyunlar {
                    adet: 1,
                    sablon: Sablon {
                        ayarlar: a.ayarlar.clone(),
                        hedef_sunucu: a.hedef_sunucu.clone(),
                        mod_sunucusu: a.mod_sunucusu.clone(),
                        modsuz: a.modsuz,
                    },
                    dizin: oyun_dizini.clone(),
                    paket: paket_pid,
                    guc,
                    hesaplar: vec![(a.yetki.uuid.clone(), a.yetki.ad.clone())],
                })
            }
        }
    }
    drop(kilit);
    let ek_oyun = a.ek;
    let hesap_uuid = a.yetki.uuid.clone();
    let hesap_ad = a.yetki.ad.clone();
    let acik_veri = json!({ "tur": "acik", "surum": id, "ek": ek_oyun, "hesap": hesap_ad });
    kr.adim("Java başlatma");
    let olcum = std::sync::Arc::new(std::sync::Mutex::new(AcilisOlcumu {
        bas: kr.bas,
        surum: id.clone(),
        yukleyici: etkin.to_string(),
        mod_sayisi: n,
        hazirlik_ms: kr.bas.elapsed().as_millis(),
        adimlar: kr.adimlar,
        ilk_log_ms: None,
        menu_ms: None,
        yazildi: false,
    }));
    let surum_id = id.clone();
    tauri::async_runtime::spawn(async move {
        let acildi = std::sync::Arc::new(AtomicBool::new(false));
        // Java yeni bayrakları tanımadıysa / sanal makine kurulamadıysa
        let jvm_hata = std::sync::Arc::new(AtomicBool::new(false));
        let oku = |akis: Option<Box<dyn tokio::io::AsyncRead + Unpin + Send>>,
                   acildi: std::sync::Arc<AtomicBool>,
                   acik_veri: Value,
                   olcum: std::sync::Arc<std::sync::Mutex<AcilisOlcumu>>,
                   jvm_hata: std::sync::Arc<AtomicBool>| async move {
            let Some(akis) = akis else { return };
            // Satırları bayt olarak oku: Türkçe karakter gibi bozuk baytlar okumayı durdurmasın
            let mut okuyucu = BufReader::new(akis);
            let mut tampon: Vec<u8> = vec![];
            loop {
                tampon.clear();
                match okuyucu.read_until(b'\n', &mut tampon).await {
                    Ok(0) | Err(_) => break,
                    Ok(_) => {
                        let s = String::from_utf8_lossy(&tampon).trim_end().to_string();
                        {
                            let mut o = olcum.lock().unwrap();
                            if o.ilk_log_ms.is_none() {
                                o.ilk_log_ms = Some(o.bas.elapsed().as_millis());
                            }
                            // Ses motoru ilk kaynak yüklemesinin sonunda, ana menü gelirken başlar
                            if o.menu_ms.is_none() && s.contains("Sound engine started") {
                                o.menu_ms = Some(o.bas.elapsed().as_millis());
                                olcumu_yaz(&mut o);
                            }
                        }
                        if s.contains("Unrecognized VM option")
                            || s.contains("Could not create the Java Virtual Machine")
                            || s.contains("Error occurred during initialization of VM")
                        {
                            jvm_hata.store(true, Ordering::SeqCst);
                        }
                        // Dünyana davet: e4mc dünyaya verdiği adresi yazar; dünya kapanınca adres geçersiz
                        if let Some(adres) = e4mc_adresi(&s) {
                            crate::sunucu::dunya_adresi(Some(adres));
                        } else if s.contains("Stopping server") {
                            crate::sunucu::dunya_adresi(None);
                        }
                        log(s);
                        if !acildi.swap(true, Ordering::SeqCst) {
                            crate::oyun_durumu(acik_veri.clone());
                        }
                    }
                }
            }
        };
        let o1 = oku(
            stdout.map(|s| Box::new(s) as Box<dyn tokio::io::AsyncRead + Unpin + Send>),
            acildi.clone(),
            acik_veri.clone(),
            olcum.clone(),
            jvm_hata.clone(),
        );
        let o2 = oku(
            stderr.map(|s| Box::new(s) as Box<dyn tokio::io::AsyncRead + Unpin + Send>),
            acildi.clone(),
            acik_veri.clone(),
            olcum.clone(),
            jvm_hata.clone(),
        );
        let (_, _, kod) = tokio::join!(o1, o2, surec.wait());
        // Menüye varmadan kapandıysa (çökme) ölçüm yine yazılsın
        olcumu_yaz(&mut olcum.lock().unwrap());
        let kod = kod.ok().and_then(|k| k.code()).unwrap_or(-1);
        // Açık oyunlardan çıkar; son oyunsa güç planı ve mod paketi oturumu biter
        let (kalan, son) = {
            let mut g = ACIK.lock().unwrap();
            let kalan = match g.as_mut() {
                Some(x) => {
                    x.adet = x.adet.saturating_sub(1);
                    if let Some(i) = x.hesaplar.iter().position(|(h, _)| h == &hesap_uuid) {
                        x.hesaplar.remove(i);
                    }
                    x.adet
                }
                None => 0,
            };
            (kalan, if kalan == 0 { g.take() } else { None })
        };
        if son.as_ref().is_some_and(|s| s.guc) {
            let _ = tokio::task::spawn_blocking(performans::guc_plani_geri).await;
        }
        if ek_oyun || kalan > 0 {
            log(format!("Oyun kapandı (kod {kod}, {hesap_ad}); açık oyun: {kalan}."));
        } else {
            log(format!("Oyun kapandı (kod {kod})."));
        }
        // Yeni Java ayarlarıyla hiç açılamadıysa: kapat ve arayüze "tekrar dene" de
        let geri_al = yeni_kullanildi && kod != 0 && baslangic.elapsed().as_secs() < 30 && jvm_hata.load(Ordering::SeqCst);
        if geri_al {
            crate::ayarlar::kaydet(&json!({ "javaYeni": false }));
            log("Java hızlandırmaları bu bilgisayarda çalışmadı, kapatıldı.");
        }
        crate::oyun_durumu(json!({
            "tur": "kapandi", "surum": surum_id, "kod": kod, "javaGeriAlindi": geri_al,
            "ek": ek_oyun, "hesap": hesap_ad, "kalan": kalan
        }));
        // Mod paketi (son oyun kapanınca): KCZ ayarlarını ortak klasöre geri al, oyun klasörü normale dönsün
        if let Some(pid) = son.and_then(|s| s.paket) {
            crate::modpaket::oturum_bitti(&pid);
            paket_oturumu_bitti();
        }
    });
    Ok(())
}
