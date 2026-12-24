// KCZ AFK: karakter seçili sunucuda, oyun açılmadan bekler. Aynı anda en fazla 3 AFK (her biri ~1 GB bellek).
// AFK 1 oyun-verileri/afk, AFK 2 ve 3 oyun-verileri/afk-2, afk-3 klasöründe; her birinin kendi hesabı, sunucusu ve ayarı var.
// Sunucu /login isterse launcher'da kayıtlı şifre (sifre.rs, normal oyunla aynı kasa) AFK açılırken oyuna verilir.
//
// Oyun normal oyundan ayrı bir klasörde (oyun-verileri/afk) sadece Fabric API + KCZ Client ile, en fazla 1 GB
// bellekle açılır. KCZ Client "-Dkcz.afk=<klasör>" görünce AFK moduna geçer: penceresini gizler, saniyede birkaç kare
// çizer, kopunca yeniden bağlanır, ara sıra etrafa bakar, acıkınca yer, ölünce yeniden doğar.
//
// Launcher ile oyun dosyayla konuşur: oyun <klasör>/durum.json yazar (2 sn'de bir), launcher <klasör>/ayar.json ve
// <klasör>/komut.txt yazar. Dosyayla olduğu için launcher kapanıp açılsa da AFK'yı görmeye ve durdurmaya devam eder.
// Normal oyunun klasörüne, modlarına ve ayarlarına dokunulmaz. AFK sürerken oyun da oynanabilir (başka sunucuda
// ya da başka hesapla); sadece aynı hesapla aynı sunucuya OYNA'ya basılınca AFK önce durur (sunucu birini atar).
use crate::ortak::*;
use crate::{ayarlar, hesap, istemci, oyun, performans, surumler, yukleyici};
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};

/// En fazla kaç AFK aynı anda
pub const EN_COK: u8 = 3;
use tokio::io::{AsyncBufReadExt, BufReader};

/// Hazırlık (indirme/kurulum) sürüyor
static HAZIRLANIYOR: AtomicBool = AtomicBool::new(false);
/// Bu launcher'ın açtığı AFK oyunu hâlâ çalışıyor (durum.json henüz yazılmamış olabilir). Sıra: AFK 1, 2, 3
static SUREC_ACIK: [AtomicBool; 3] = [AtomicBool::new(false), AtomicBool::new(false), AtomicBool::new(false)];
/// İzleme döngüsü çalışıyor
static IZLENIYOR: [AtomicBool; 3] = [AtomicBool::new(false), AtomicBool::new(false), AtomicBool::new(false)];
/// Oyunun açıldığı an (ms)
static ACILIS_MS: [AtomicU64; 3] = [AtomicU64::new(0), AtomicU64::new(0), AtomicU64::new(0)];
/// Uyku engeli: en az bir AFK "bilgisayar uyumasın" diyorsa açık
static UYKU_ISTEYEN: [AtomicBool; 3] = [AtomicBool::new(false), AtomicBool::new(false), AtomicBool::new(false)];

fn i(no: u8) -> usize {
    (no.clamp(1, EN_COK) - 1) as usize
}

fn no_gecerli(no: u8) -> Sonuc<u8> {
    if (1..=EN_COK).contains(&no) {
        Ok(no)
    } else {
        Err("Geçersiz AFK.".into())
    }
}

/// AFK'nın Fabric API'si (Modrinth). KCZ Client'ın da istediği tek mod.
const FABRIC_API: &str = "P7dR8mSH";
/// AFK oyununun belleği: oyun çizilmediği için 1 GB yeter
const BELLEK: &str = "-Xmx1G";

/// AFK'nın oyun klasörü (AFK 1 eski yerinde kalır: önceki sürümden kalan ayarlar kaybolmasın)
pub fn klasor(no: u8) -> PathBuf {
    if no <= 1 {
        ana_klasor().join("afk")
    } else {
        ana_klasor().join(format!("afk-{no}"))
    }
}

fn durum_klasoru(no: u8) -> PathBuf {
    klasor(no).join("kcz-afk")
}

/// Eklenmiş AFK'lar: AFK 1 her zaman; 2 ve 3 "+ AFK ekle" ile ayar dosyası oluşunca
fn ekli_afklar() -> Vec<u8> {
    (1..=EN_COK).filter(|&n| n == 1 || durum_klasoru(n).join("ayar.json").exists()).collect()
}

fn simdi_ms() -> u64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0)
}

/// Hazırlık bitince (hata olsa da) işareti kaldırır
struct Hazirlik;
impl Hazirlik {
    fn al() -> Sonuc<Self> {
        if HAZIRLANIYOR.swap(true, Ordering::SeqCst) {
            return Err("KCZ AFK hazırlanıyor, biraz bekle.".into());
        }
        Ok(Hazirlik)
    }
}
impl Drop for Hazirlik {
    fn drop(&mut self) {
        HAZIRLANIYOR.store(false, Ordering::SeqCst);
    }
}

/* ---------- Dosyalar ---------- */

fn json_oku(yol: &std::path::Path) -> Option<Value> {
    std::fs::read_to_string(yol).ok().and_then(|m| serde_json::from_str(&m).ok())
}

fn durum_oku(no: u8) -> Option<Value> {
    json_oku(&durum_klasoru(no).join("durum.json"))
}

/// Ayarlar: oyun (hareket, baglan, ye, dogus) ve launcher (discord, uyku, sinirSaat, sunucu) birlikte
pub fn ayar_oku(no: u8) -> Value {
    let mut a = json!({
        "hareket": true, "baglan": true, "ye": true, "dogus": true,
        "discord": true, "uyku": true, "sinirSaat": 0, "acilistaBaslat": false,
        "hasarBildir": true, "kacis": false, "otoVur": false, "komutlar": [],
        "zaman": { "acik": false, "bas": "01:00", "bit": "09:00" }
    });
    if let Some(Value::Object(k)) = json_oku(&durum_klasoru(no).join("ayar.json")) {
        for (x, v) in k {
            a[x] = v;
        }
    }
    a
}

fn ayar_yaz(no: u8, a: &Value) {
    let _ = std::fs::create_dir_all(durum_klasoru(no));
    let _ = std::fs::write(durum_klasoru(no).join("ayar.json"), serde_json::to_string_pretty(a).unwrap_or_default());
}

fn komut_yaz(no: u8, satir: &str) -> Sonuc<()> {
    use std::io::Write;
    let _ = std::fs::create_dir_all(durum_klasoru(no));
    let mut f = std::fs::OpenOptions::new()
        .create(true)
        .append(true)
        .open(durum_klasoru(no).join("komut.txt"))
        .h()?;
    writeln!(f, "{satir}").h()
}

/// Durum dosyası taze mi (oyun 2 sn'de bir yazar) ve oyun hâlâ içeride mi
fn durum_canli(d: &Value) -> bool {
    let z = d["z"].as_u64().unwrap_or(0);
    let baglanti = d["baglanti"].as_str().unwrap_or("");
    simdi_ms().saturating_sub(z) < 15_000 && !matches!(baglanti, "kapandi" | "durdu" | "baskaYerden" | "canAz")
}

/// Bu AFK açık mı (bu launcher açtıysa ya da önceki launcher'dan kalmış ve hâlâ çalışıyorsa)
pub fn calisiyor(no: u8) -> bool {
    SUREC_ACIK[i(no)].load(Ordering::SeqCst) || durum_oku(no).is_some_and(|d| durum_canli(&d))
}

/// Açık AFK sayısı
pub fn acik_sayisi() -> usize {
    (1..=EN_COK).filter(|&n| calisiyor(n)).count()
}

/// AFK hangi hesap ve sunucuyla açıldı (oturum.json)
fn oturum(no: u8) -> Option<Value> {
    json_oku(&durum_klasoru(no).join("oturum.json"))
}

/// Sunucu adresi karşılaştırması: küçük harf, varsayılan port (25565) yok sayılır
fn adres_temiz(a: &str) -> String {
    let a = a.trim().trim_end_matches('.').to_lowercase();
    match a.strip_suffix(":25565") {
        Some(x) => x.to_string(),
        None => a,
    }
}

fn uuid_temiz(u: &str) -> String {
    u.replace('-', "").to_lowercase()
}

/// Bu hesapla bu sunucuda açık AFK hangisi (sunucu aynı hesabı iki kez almaz, birini atar)
fn cakisan(hedef: &str, hesap_uuid: &str, haric: u8) -> Option<u8> {
    (1..=EN_COK).filter(|&n| n != haric && calisiyor(n)).find(|&n| match oturum(n) {
        Some(o) => uuid_temiz(&metin(&o, "hesap")) == uuid_temiz(hesap_uuid) && adres_temiz(&metin(&o, "sunucu")) == adres_temiz(hedef),
        // Hangi hesapla açıldığı bilinmiyorsa (eski oturum) güvenli taraf: çakışıyor say
        None => true,
    })
}

/// OYNA bu hesapla bu sunucuya girecek: aynı hesapla aynı sunucudaki AFK önce durur. Başka sunucudaki ya da başka
/// hesaptaki AFK'lar sürer.
pub async fn cakisani_durdur(hedef: Option<&str>, hesap_uuid: &str) -> bool {
    let Some(h) = hedef.filter(|h| !h.trim().is_empty()) else { return false };
    let mut durdu = false;
    while let Some(n) = cakisan(h, hesap_uuid, 0) {
        let _ = durdur(n).await;
        durdu = true;
        if calisiyor(n) {
            break;
        }
    }
    durdu
}

/// KCZ AFK eklendi mi ("Ekle · tek tık" AFK 1'i hazırlar)
fn kurulu_surum() -> Option<String> {
    std::fs::read_to_string(klasor(1).join(".kcz-afk-kurulu"))
        .ok()
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty() && klasor(1).join("mods").join("kcz-client.jar").exists())
}

/* ---------- Sürüm ve hazırlık ---------- */

/// Sunucunun oynandığı sürüm (sunucuya özel profil varsa onunki), KCZ Client'ın desteklediği sürümlerden olmalı
fn surum_sec(sunucu: &str) -> Sonuc<String> {
    let a = ayarlar::getir();
    let mc = a
        .sunucu_profilleri
        .get(sunucu)
        .map(|p| p.surum.clone())
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| a.mc_surum.clone());
    if istemci::jar_bul(&mc).is_none() {
        return Err(format!(
            "KCZ AFK {mc} sürümünde çalışmıyor. Şu sürümlerde çalışır: {}. Ayarlar'dan sürümü değiştirip tekrar dene.",
            istemci::desteklenen_surumler().join(", ")
        ));
    }
    Ok(mc)
}

fn secili_sunucu(no: u8, istenen: Option<String>) -> Sonuc<String> {
    let s = istenen
        .filter(|s| !s.trim().is_empty())
        .or_else(|| ayar_oku(no)["sunucu"].as_str().map(String::from).filter(|s| !s.is_empty()))
        .or_else(|| Some(ayarlar::getir().secili_sunucu).filter(|s| !s.is_empty()))
        .ok_or("Önce AFK kalacağın sunucuyu seç.")?;
    let s = s.trim().to_string();
    if s.len() > 255 || s.chars().any(|c| c.is_whitespace() || c.is_control()) {
        return Err("Sunucu adresi geçersiz.".into());
    }
    Ok(s)
}

fn ilerleme(no: u8, yuzde: u64, metin: &str) {
    gonder("afk", json!({ "tur": "ilerleme", "no": no, "yuzde": yuzde, "metin": metin }));
}

struct Hazir {
    vanilla: Value,
    java: PathBuf,
    cocuk: Value,
}

/// Sürüm, Java, Fabric, Fabric API ve KCZ Client'ı AFK klasörüne hazırlar ("Ekle" ve her başlatma)
async fn hazirla(no: u8, mc: &str) -> Sonuc<Hazir> {
    ilerleme(no, 5, "Minecraft hazırlanıyor…");
    let (vanilla, java) = oyun::surum_ve_java(mc).await?;
    ilerleme(no, 55, "Fabric hazırlanıyor…");
    let Some(yukleyici::Ek::Profil(cocuk)) = yukleyici::hazirla("fabric", mc).await else {
        return Err("Fabric hazırlanamadı. İnternetini kontrol edip tekrar dene.".into());
    };
    ilerleme(no, 75, "KCZ AFK hazırlanıyor…");
    let jar = istemci::jar_bul(mc).ok_or("KCZ AFK bu sürümde yok.")?;
    let kaynak = performans::klasor_hazirla("kcz-istemci", vec![vec![FABRIC_API]], mc, "fabric", Some("KCZ AFK hazırlanıyor…")).await;

    // AFK'nın mods klasörü: sadece Fabric API + KCZ Client (kullanıcının modları buraya gelmez)
    let mods = klasor(no).join("mods");
    std::fs::create_dir_all(&mods).h()?;
    if let Ok(d) = std::fs::read_dir(&mods) {
        for e in d.flatten() {
            let _ = std::fs::remove_file(e.path());
        }
    }
    let mut api = false;
    if let Ok(d) = std::fs::read_dir(&kaynak) {
        for e in d.flatten() {
            let ad = e.file_name().to_string_lossy().to_string();
            if ad.ends_with(".jar") && ad != "kcz-client.jar" {
                if std::fs::copy(e.path(), mods.join(&ad)).is_ok() && ad.to_lowercase().contains("fabric-api") {
                    api = true;
                }
            }
        }
    }
    if !api {
        return Err("Fabric API indirilemedi. İnternetini kontrol edip tekrar dene.".into());
    }
    std::fs::write(mods.join("kcz-client.jar"), jar).h()?;
    let _ = std::fs::write(klasor(no).join(".kcz-afk-kurulu"), mc);
    ilerleme(no, 95, "Hazır");
    Ok(Hazir { vanilla, java, cocuk })
}

/// AFK oyununun ayarları: en düşük görüntü, ses kapalı, pencere arkadayken duraklamasın. Kullanıcının dilini alır.
fn oyun_ayarlari(no: u8) {
    let yol = klasor(no).join("options.txt");
    let mut satirlar: Vec<String> = std::fs::read_to_string(&yol)
        .map(|m| m.lines().map(String::from).collect())
        .unwrap_or_default();
    let dil = std::fs::read_to_string(oyun_klasoru().join("options.txt"))
        .ok()
        .and_then(|m| m.lines().find(|l| l.starts_with("lang:")).map(|l| l[5..].trim().to_string()))
        .filter(|l| !l.is_empty())
        .unwrap_or_else(|| "tr_tr".into());
    let istenen: Vec<(&str, String)> = vec![
        ("renderDistance", "2".into()),
        ("simulationDistance", "5".into()),
        ("maxFps", "10".into()),
        ("enableVsync", "false".into()),
        ("pauseOnLostFocus", "false".into()),
        ("soundCategory_master", "0.0".into()),
        ("particles", "2".into()),
        ("renderClouds", "\"false\"".into()),
        ("entityShadows", "false".into()),
        ("mipmapLevels", "0".into()),
        ("biomeBlendRadius", "0".into()),
        ("fullscreen", "false".into()),
        ("narrator", "0".into()),
        ("onboardAccessibility", "false".into()),
        ("tutorialStep", "none".into()),
        ("skipMultiplayerWarning", "true".into()),
        ("joinedFirstServer", "true".into()),
        ("lang", dil),
    ];
    for (k, v) in istenen {
        let on = format!("{k}:");
        let yeni = format!("{k}:{v}");
        match satirlar.iter_mut().find(|l| l.starts_with(&on)) {
            Some(l) => *l = yeni,
            None => satirlar.push(yeni),
        }
    }
    let _ = std::fs::write(&yol, satirlar.join("\n") + "\n");
}

/* ---------- Başlatma ---------- */

/// AFK'nın hesabı: ayarda seçilen hesap (launcher'da kayıtlıysa), yoksa launcher'ın açık hesabı
async fn yetki_al(no: u8) -> Sonuc<hesap::Oturum> {
    let secili = metin(&ayar_oku(no), "hesap");
    if !secili.is_empty() && hesap::uuidler().iter().any(|u| uuid_temiz(u) == uuid_temiz(&secili)) {
        return hesap::hesap_yetkisi(&secili).await;
    }
    hesap::yetki().await.ok_or_else(|| "Önce hesabınla giriş yap.".to_string())
}

pub async fn baslat(no: u8, istenen: Option<String>) -> Sonuc<()> {
    let no = no_gecerli(no)?;
    if calisiyor(no) {
        return Err(format!("AFK {no} zaten açık."));
    }
    let _k = Hazirlik::al()?;
    let sunucu = secili_sunucu(no, istenen)?;
    let mc = surum_sec(&sunucu)?;
    let yetki = yetki_al(no).await?;
    // Oyun bu hesapla aynı sunucuda açıksa AFK girince sunucu oyundakini atar
    if oyun::hesabin_sunucusu(&yetki.uuid).is_some_and(|s| adres_temiz(&s) == adres_temiz(&sunucu)) {
        return Err(format!("{} ile şu an bu sunucuda oynuyorsun. AFK'yı başka bir sunucuda ya da başka hesapla başlat.", yetki.ad));
    }
    if let Some(n) = cakisan(&sunucu, &yetki.uuid, no) {
        return Err(format!("{} zaten bu sunucuda AFK {n}'de. Aynı sunucuya ikinci AFK için başka bir hesap seç.", yetki.ad));
    }
    let h = hazirla(no, &mc).await?;
    ilerleme(no, 97, "Sunucuya bağlanılıyor…");

    let kok = kurulum_klasoru();
    let kutuphane_kok = kok.join("libraries");
    let oyun_dizini = klasor(no);
    let durum_dizini = durum_klasoru(no);
    std::fs::create_dir_all(&durum_dizini).h()?;
    for f in ["durum.json", "komut.txt"] {
        let _ = std::fs::remove_file(durum_dizini.join(f));
    }
    let mut a = ayar_oku(no);
    a["sunucu"] = json!(sunucu);
    ayar_yaz(no, &a);
    let _ = std::fs::write(
        durum_dizini.join("oturum.json"),
        json!({ "hesap": yetki.uuid, "ad": yetki.ad, "sunucu": sunucu }).to_string(),
    );
    oyun_ayarlari(no);
    // Sunucu /login isterse: kayıtlı şifre tek seferlik dosyayla oyuna gider (oyun okuyunca siler)
    let config = oyun_dizini.join("config");
    let _ = std::fs::create_dir_all(&config);
    if crate::sifre::oyuna_ver(&config, &sunucu, &yetki.ad) {
        log(format!("AFK {no}: kayıtlı sunucu şifresi oyuna verildi."));
    }

    // Kütüphaneler: önce Fabric'inkiler (aynı kütüphanenin yeni sürümü kazanır)
    let mut tum: Vec<Value> = h.cocuk["libraries"].as_array().cloned().unwrap_or_default();
    tum.extend(h.vanilla["libraries"].as_array().cloned().unwrap_or_default());
    let mut gorulen = HashSet::new();
    let mut sinif_yolu: Vec<String> = vec![];
    for l in &tum {
        if !surumler::kural_uygun(l.get("rules"), &surumler::ozellik_yok) || l.get("natives").is_some() {
            continue;
        }
        if !gorulen.insert(oyun::kutuphane_anahtari(&metin(l, "name"))) {
            continue;
        }
        if let Some(y) = oyun::kutuphane_yolu(l, &kutuphane_kok) {
            let s = y.display().to_string();
            if !sinif_yolu.contains(&s) {
                sinif_yolu.push(s);
            }
        }
    }
    sinif_yolu.push(surumler::istemci_jar(&mc).display().to_string());
    let natives = kok.join("natives").join(&mc);
    {
        let (t, k, n) = (tum.clone(), kutuphane_kok.clone(), natives.clone());
        tokio::task::spawn_blocking(move || oyun::natives_cikar(&t, &k, &n)).await.h()?;
    }

    let indeks_id = metin(&h.vanilla["assetIndex"], "id");
    let assets = kok.join("assets");
    let ozellik = |f: &str| f == "is_quick_play_multiplayer";
    // Bellek az, çöp toplayıcı tek iş parçacıklı: arka planda sessiz dursun
    let mut jvm: Vec<String> = vec![BELLEK.into(), "-Xms256M".into(), "-XX:+UseSerialGC".into()];
    let mut oyun_arg: Vec<String> = vec![];
    oyun::argumanlari_topla(&h.vanilla["arguments"]["jvm"], &ozellik, &mut jvm);
    oyun::argumanlari_topla(&h.cocuk["arguments"]["jvm"], &ozellik, &mut jvm);
    oyun::argumanlari_topla(&h.vanilla["arguments"]["game"], &ozellik, &mut oyun_arg);
    oyun::argumanlari_topla(&h.cocuk["arguments"]["game"], &ozellik, &mut oyun_arg);
    if let Some(f) = h.vanilla["logging"]["client"].get("file") {
        let yol = assets.join("log_configs").join(metin(f, "id"));
        let arg = metin(&h.vanilla["logging"]["client"], "argument");
        if yol.exists() && !arg.is_empty() {
            jvm.push(arg.replace("${path}", &yol.display().to_string()));
        }
    }
    jvm.push("-Dminecraft.launcher.brand=kcz-launcher".into());
    jvm.push(format!("-Dminecraft.launcher.version={}", env!("KCZ_SURUM")));
    jvm.push(format!("-Dkcz.afk={}", durum_dizini.display()));
    jvm.push(format!("-Dkcz.afkSunucu={sunucu}"));
    let ana_sinif = Some(metin(&h.cocuk, "mainClass"))
        .filter(|x| !x.is_empty())
        .unwrap_or_else(|| metin(&h.vanilla, "mainClass"));
    let surum_adi = Some(metin(&h.cocuk, "id")).filter(|x| !x.is_empty()).unwrap_or_else(|| mc.clone());

    let mut d: HashMap<&str, String> = HashMap::new();
    d.insert("auth_player_name", yetki.ad.clone());
    d.insert("version_name", surum_adi);
    d.insert("game_directory", oyun_dizini.display().to_string());
    d.insert("assets_root", assets.display().to_string());
    d.insert("game_assets", assets.display().to_string());
    d.insert("assets_index_name", indeks_id);
    d.insert("auth_uuid", yetki.uuid.clone());
    d.insert("auth_access_token", yetki.erisim.clone());
    d.insert("auth_session", yetki.erisim.clone());
    d.insert("clientid", String::new());
    d.insert("auth_xuid", String::new());
    d.insert("user_type", "msa".into());
    d.insert("user_properties", "{}".into());
    d.insert("version_type", "release".into());
    d.insert("natives_directory", natives.display().to_string());
    d.insert("launcher_name", "kcz-launcher".into());
    d.insert("launcher_version", env!("KCZ_SURUM").into());
    d.insert("classpath", sinif_yolu.join(yol_ayirici()));
    d.insert("classpath_separator", yol_ayirici().into());
    d.insert("library_directory", kutuphane_kok.display().to_string());
    d.insert("quickPlayMultiplayer", sunucu.clone());

    let mut argumanlar: Vec<String> = jvm.iter().map(|x| oyun::degistir(x, &d)).collect();
    argumanlar.push(ana_sinif);
    argumanlar.extend(oyun_arg.iter().map(|x| oyun::degistir(x, &d)));
    let gosterilen: Vec<String> = argumanlar
        .iter()
        .map(|x| if !yetki.erisim.is_empty() && x == &yetki.erisim { "********".to_string() } else { x.clone() })
        .collect();
    log(format!("KCZ AFK {no} başlatılıyor ({sunucu}, {mc}, {}): {} {}", yetki.ad, h.java.display(), gosterilen.join(" ")));

    let mut komut = tokio::process::Command::new(&h.java);
    komut
        .args(&argumanlar)
        .current_dir(&oyun_dizini)
        .stdin(std::process::Stdio::null())
        .stdout(std::process::Stdio::piped())
        .stderr(std::process::Stdio::piped());
    #[cfg(windows)]
    komut.creation_flags(PENCERESIZ);
    let mut surec = komut.spawn().map_err(|e| format!("KCZ AFK başlatılamadı: {e}"))?;
    let pid = surec.id().unwrap_or(0);
    let _ = std::fs::write(durum_dizini.join("pid"), pid.to_string());
    SUREC_ACIK[i(no)].store(true, Ordering::SeqCst);
    ACILIS_MS[i(no)].store(simdi_ms(), Ordering::SeqCst);
    gonder("afk", json!({ "tur": "acildi", "no": no, "sunucu": sunucu, "surum": mc }));

    let stdout = surec.stdout.take();
    let stderr = surec.stderr.take();
    tauri::async_runtime::spawn(async move {
        // Oyunun çıktısı okunmazsa boru dolar ve oyun takılır: hepsi okunur, AFK satırları ve hatalar kayda yazılır
        async fn oku<R: tokio::io::AsyncRead + Unpin>(akis: Option<R>) {
            let Some(akis) = akis else { return };
            let mut okuyucu = BufReader::new(akis);
            let mut tampon: Vec<u8> = vec![];
            loop {
                tampon.clear();
                match okuyucu.read_until(b'\n', &mut tampon).await {
                    Ok(0) | Err(_) => break,
                    Ok(_) => {
                        let s = String::from_utf8_lossy(&tampon).trim_end().to_string();
                        if s.contains("[KCZ AFK]") || s.contains("FATAL") || s.contains("Exception in") {
                            log(format!("AFK: {s}"));
                        }
                    }
                }
            }
        }
        let (_, _, kod) = tokio::join!(oku(stdout), oku(stderr), surec.wait());
        let kod = kod.ok().and_then(|k| k.code()).unwrap_or(-1);
        SUREC_ACIK[i(no)].store(false, Ordering::SeqCst);
        log(format!("KCZ AFK {no} kapandı (kod {kod})."));
        gonder("afk", json!({ "tur": "kapandi", "no": no, "kod": kod, "durum": durum_oku(no) }));
    });
    izle(no);
    Ok(())
}

/// "Ekle · tek tık": AFK'yı başlatmadan indirip hazırlar
pub async fn kur(istenen: Option<String>) -> Sonuc<String> {
    let _k = Hazirlik::al()?;
    let mc = match secili_sunucu(1, istenen) {
        Ok(s) => surum_sec(&s)?,
        Err(_) => {
            let mc = ayarlar::getir().mc_surum;
            if istemci::jar_bul(&mc).is_none() {
                return Err(format!(
                    "KCZ AFK {mc} sürümünde çalışmıyor. Şu sürümlerde çalışır: {}.",
                    istemci::desteklenen_surumler().join(", ")
                ));
            }
            mc
        }
    };
    hazirla(1, &mc).await?;
    gonder("afk", json!({ "tur": "kuruldu", "no": 1, "surum": mc }));
    Ok(mc)
}

/// AFK'yı durdurur: önce oyuna "dur" der (sunucudan düzgün çıkar), 20 sn'de kapanmazsa işlemi kapatır
pub async fn durdur(no: u8) -> Sonuc<()> {
    let no = no_gecerli(no)?;
    if !calisiyor(no) {
        return Ok(());
    }
    let _ = komut_yaz(no, "dur");
    for _ in 0..40 {
        tokio::time::sleep(std::time::Duration::from_millis(500)).await;
        if !calisiyor(no) {
            return Ok(());
        }
    }
    let pid = std::fs::read_to_string(durum_klasoru(no).join("pid"))
        .ok()
        .and_then(|s| s.trim().parse::<u32>().ok())
        .unwrap_or(0);
    if pid > 0 {
        log(format!("KCZ AFK {no} cevap vermedi, kapatılıyor (pid {pid})."));
        surec_kapat(pid);
    }
    let _ = std::fs::remove_file(durum_klasoru(no).join("durum.json"));
    SUREC_ACIK[i(no)].store(false, Ordering::SeqCst);
    Ok(())
}

fn surec_kapat(pid: u32) {
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        let _ = std::process::Command::new("taskkill")
            .args(["/PID", &pid.to_string(), "/T", "/F"])
            .creation_flags(PENCERESIZ)
            .status();
    }
    #[cfg(not(windows))]
    {
        let _ = std::process::Command::new("kill").args(["-9", &pid.to_string()]).status();
    }
}

/* ---------- İzleme: arayüze durum, Discord'a bildirim, süre sınırı, uyku engeli ---------- */

/// Launcher açılınca: önceki oturumdan kalan AFK hâlâ çalışıyorsa izlemeye devam et
pub fn baslangic() {
    for n in 1..=EN_COK {
        if calisiyor(n) {
            log(format!("Önceki oturumdan kalan KCZ AFK {n} çalışıyor, izleniyor."));
            izle(n);
        }
    }
    zamanlayici();
}

/// "SS:DD" (00:00 - 23:59)
fn saat_gecerli(s: &str) -> bool {
    let b = s.as_bytes();
    b.len() == 5
        && b[2] == b':'
        && s[..2].parse::<u8>().is_ok_and(|h| h < 24 && b[0].is_ascii_digit() && b[1].is_ascii_digit())
        && s[3..].parse::<u8>().is_ok_and(|m| m < 60 && b[3].is_ascii_digit() && b[4].is_ascii_digit())
}

/// Zamanlayıcı: her AFK'nın "zaman" ayarı açıksa her gün başlangıç saatinde başlatır, bitiş saatinde durdurur.
/// Launcher açıkken (saatin yanında küçülmüşken de) çalışır; launcher kapalıysa o günkü saat kaçar.
fn zamanlayici() {
    tauri::async_runtime::spawn(async {
        // AFK no + "bas"/"bit" → en son hangi gün çalıştı (aynı dakikada iki kez olmasın)
        let mut yapilan: HashMap<(u8, &'static str), String> = HashMap::new();
        loop {
            tokio::time::sleep(std::time::Duration::from_secs(20)).await;
            let simdi = chrono::Local::now();
            let saat = simdi.format("%H:%M").to_string();
            let gun = simdi.format("%Y-%m-%d").to_string();
            for no in ekli_afklar() {
                let z = ayar_oku(no)["zaman"].clone();
                if z["acik"].as_bool() != Some(true) {
                    continue;
                }
                for (tur, anahtar) in [("bas", "bas"), ("bit", "bit")] {
                    if metin(&z, anahtar) != saat || yapilan.get(&(no, tur)) == Some(&gun) {
                        continue;
                    }
                    yapilan.insert((no, tur), gun.clone());
                    if tur == "bas" && !calisiyor(no) {
                        log(format!("Zamanlayıcı: KCZ AFK {no} başlatılıyor ({saat})."));
                        tauri::async_runtime::spawn(async move {
                            if let Err(e) = baslat(no, None).await {
                                log(format!("Zamanlayıcı: KCZ AFK {no} başlatılamadı: {e}"));
                                gonder("afk", json!({ "tur": "hata", "no": no, "hata": format!("Zamanlayıcı başlatamadı: {e}") }));
                            }
                        });
                    } else if tur == "bit" && calisiyor(no) {
                        log(format!("Zamanlayıcı: KCZ AFK {no} durduruluyor ({saat})."));
                        tauri::async_runtime::spawn(async move {
                            let _ = durdur(no).await;
                        });
                    }
                }
            }
        }
    });
}

/// Uyku engeli bütün AFK'lar için tek: biri istese yeter. Son AFK bitince kalkar.
static UYKU: std::sync::Mutex<Option<UykuEngeli>> = std::sync::Mutex::new(None);

fn uyku_guncelle() {
    let iste = UYKU_ISTEYEN.iter().any(|x| x.load(Ordering::SeqCst));
    let mut u = UYKU.lock().unwrap();
    if iste {
        u.get_or_insert_with(UykuEngeli::yeni).ayarla(true);
    } else if let Some(e) = u.take() {
        e.ayarla(false);
    }
}

fn izle(no: u8) {
    if IZLENIYOR[i(no)].swap(true, Ordering::SeqCst) {
        return;
    }
    tauri::async_runtime::spawn(async move {
        let mut olmeyen = 0u32;
        let bildirilen_yol = durum_klasoru(no).join("bildirilen");
        loop {
            tokio::time::sleep(std::time::Duration::from_secs(2)).await;
            let a = ayar_oku(no);
            // AFK sürerken bilgisayar uyku moduna geçmez (uyursa AFK düşer); ayarı yok, AFK bitince eski hâline döner
            UYKU_ISTEYEN[i(no)].store(true, Ordering::SeqCst);
            uyku_guncelle();
            let d = durum_oku(no);
            if let Some(d) = &d {
                gonder("afk", json!({ "tur": "durum", "no": no, "durum": d, "calisiyor": calisiyor(no) }));
                // Discord bildirimleri: her olay bir kez (launcher yeniden açılsa da)
                let anahtar = d["baslangic"].as_u64().unwrap_or(0);
                let son: (u64, u64) = std::fs::read_to_string(&bildirilen_yol)
                    .ok()
                    .and_then(|s| {
                        let mut p = s.trim().split(':');
                        Some((p.next()?.parse().ok()?, p.next()?.parse().ok()?))
                    })
                    .unwrap_or((0, 0));
                let mut en_son = if son.0 == anahtar { son.1 } else { 0 };
                let ilk = son.0 != anahtar;
                if let Some(olaylar) = d["olaylar"].as_array() {
                    for o in olaylar {
                        let no = o["no"].as_u64().unwrap_or(0);
                        if no <= en_son {
                            continue;
                        }
                        en_son = no;
                        // Launcher yeni açıldıysa eskiden kalan olaylar gönderilmez, sadece bundan sonrakiler
                        if ilk && simdi_ms().saturating_sub(o["z"].as_u64().unwrap_or(0)) > 60_000 {
                            continue;
                        }
                        if o["bildir"].as_bool() == Some(true) && a["discord"].as_bool().unwrap_or(true) {
                            let (tur, yazi) = (metin(o, "tur"), metin(o, "yazi"));
                            let (s, ad) = (metin(d, "sunucu"), metin(d, "ad"));
                            tauri::async_runtime::spawn(async move {
                                if let Err(e) = crate::sunucu::afk_bildir(&tur, &yazi, &s, &ad).await {
                                    log(format!("AFK bildirimi gönderilemedi: {e}"));
                                }
                            });
                        }
                    }
                }
                let _ = std::fs::write(&bildirilen_yol, format!("{anahtar}:{en_son}"));
                // Süre sınırı (ör. 8 saat sonra kapat)
                let saat = a["sinirSaat"].as_u64().unwrap_or(0);
                let bas = d["baslangic"].as_u64().unwrap_or(0);
                if saat > 0 && bas > 0 && simdi_ms().saturating_sub(bas) > saat * 3_600_000 && durum_canli(d) {
                    log(format!("KCZ AFK {no}: {saat} saat doldu, durduruluyor."));
                    let _ = komut_yaz(no, "dur");
                }
            }
            // Oyun açılırken durum dosyası bir süre olmayabilir: 3 dakika bekle
            let acilis_yeni = simdi_ms().saturating_sub(ACILIS_MS[i(no)].load(Ordering::SeqCst)) < 180_000;
            if calisiyor(no) || (acilis_yeni && SUREC_ACIK[i(no)].load(Ordering::SeqCst)) {
                olmeyen = 0;
            } else {
                olmeyen += 1;
                if olmeyen >= 3 {
                    break;
                }
            }
        }
        UYKU_ISTEYEN[i(no)].store(false, Ordering::SeqCst);
        uyku_guncelle();
        IZLENIYOR[i(no)].store(false, Ordering::SeqCst);
        gonder("afk", json!({ "tur": "bitti", "no": no, "durum": durum_oku(no) }));
    });
}

/// AFK sürerken Windows uyku moduna geçmesin (ekran kapanabilir). AFK bitince eski hâline döner.
struct UykuEngeli {
    #[cfg(windows)]
    durdur: std::sync::mpsc::Sender<bool>,
}

impl UykuEngeli {
    #[cfg(windows)]
    fn yeni() -> Self {
        #[link(name = "kernel32")]
        extern "system" {
            fn SetThreadExecutionState(bayrak: u32) -> u32;
        }
        const ES_CONTINUOUS: u32 = 0x8000_0000;
        const ES_SYSTEM_REQUIRED: u32 = 0x0000_0001;
        let (tx, rx) = std::sync::mpsc::channel::<bool>();
        // Bu ayar iş parçacığına bağlı: kendi iş parçacığında tutulur, kanal kapanınca bırakılır
        std::thread::spawn(move || {
            let mut acik = false;
            while let Ok(istek) = rx.recv() {
                if istek != acik {
                    acik = istek;
                    let b = if acik { ES_CONTINUOUS | ES_SYSTEM_REQUIRED } else { ES_CONTINUOUS };
                    unsafe {
                        SetThreadExecutionState(b);
                    }
                }
            }
            unsafe {
                SetThreadExecutionState(ES_CONTINUOUS);
            }
        });
        UykuEngeli { durdur: tx }
    }
    #[cfg(not(windows))]
    fn yeni() -> Self {
        UykuEngeli {}
    }
    #[cfg(windows)]
    fn ayarla(&self, acik: bool) {
        let _ = self.durdur.send(acik);
    }
    #[cfg(not(windows))]
    fn ayarla(&self, _acik: bool) {}
}

/* ---------- Arayüz komutları ---------- */

/// AFK'nın hesabı (ayarda seçilen ya da launcher'ın açık hesabı): uuid ve ad
fn hesap_bilgisi(no: u8, hesaplar: &Value) -> Value {
    let liste = hesaplar["liste"].as_array().cloned().unwrap_or_default();
    let secili = metin(&ayar_oku(no), "hesap");
    let aktif = metin(hesaplar, "aktif");
    let bul = |u: &str| liste.iter().find(|x| !u.is_empty() && uuid_temiz(&metin(x, "uuid")) == uuid_temiz(u)).cloned();
    match bul(&secili).or_else(|| bul(&aktif)) {
        Some(h) => json!({ "uuid": metin(&h, "uuid"), "ad": metin(&h, "ad") }),
        None => Value::Null,
    }
}

fn afk_ozeti(no: u8, hesaplar: &Value) -> Value {
    let a = ayar_oku(no);
    let sunucu = secili_sunucu(no, None).ok();
    let (surum, surum_hatasi) = match sunucu.as_deref().map(surum_sec) {
        Some(Ok(s)) => (Some(s), None),
        Some(Err(e)) => (None, Some(e)),
        None => (None, None),
    };
    let hesap = hesap_bilgisi(no, hesaplar);
    // Açıksa şifre, gerçekten girilen hesabın adına bakılır
    let ad = oturum(no).filter(|_| calisiyor(no)).map(|o| metin(&o, "ad")).unwrap_or_else(|| metin(&hesap, "ad"));
    let sifre_kayitli = match &sunucu {
        Some(s) if !ad.is_empty() => crate::sifre::getir(s, &ad).is_some(),
        _ => false,
    };
    json!({
        "no": no,
        "calisiyor": calisiyor(no),
        "durum": durum_oku(no),
        "ayar": a,
        "sunucu": sunucu,
        "surum": surum,
        "surumHatasi": surum_hatasi,
        "hesap": hesap,
        "sifreKayitli": sifre_kayitli,
    })
}

#[tauri::command]
pub async fn afk_bilgi() -> Value {
    let hesaplar = hesap::hesaplar();
    let afklar: Vec<Value> = ekli_afklar().into_iter().map(|n| afk_ozeti(n, &hesaplar)).collect();
    json!({
        "kurulu": kurulu_surum(),
        "hazirlaniyor": HAZIRLANIYOR.load(Ordering::SeqCst),
        "afklar": afklar,
        "enCok": EN_COK,
        "hesaplar": hesaplar["liste"],
        "destekli": istemci::desteklenen_surumler(),
    })
}

#[tauri::command]
pub async fn afk_kur(sunucu: Option<String>) -> Value {
    let s = kur(sunucu).await;
    if let Err(e) = &s {
        log(format!("KCZ AFK kurulamadı: {e}"));
    }
    sonuc_json(s)
}

#[tauri::command]
pub async fn afk_baslat(no: Option<u8>, sunucu: Option<String>) -> Value {
    let no = no.unwrap_or(1);
    let s = baslat(no, sunucu).await;
    if let Err(e) = &s {
        log(format!("KCZ AFK {no} başlatılamadı: {e}"));
        gonder("afk", json!({ "tur": "hata", "no": no, "hata": e }));
    }
    sonuc_json(s)
}

#[tauri::command]
pub async fn afk_durdur(no: Option<u8>) -> Value {
    sonuc_json(durdur(no.unwrap_or(1)).await)
}

#[tauri::command]
pub fn afk_sohbet(no: Option<u8>, metin: String) -> Value {
    let no = no.unwrap_or(1);
    let m: String = metin.chars().filter(|c| !c.is_control()).take(256).collect();
    let m = m.trim().to_string();
    if m.is_empty() {
        return json!({ "ok": false, "hata": "Boş mesaj gönderilemez." });
    }
    if no_gecerli(no).is_err() || !calisiyor(no) {
        return json!({ "ok": false, "hata": "Bu AFK açık değil." });
    }
    sonuc_json(komut_yaz(no, &format!("sohbet {m}")))
}

/// Ayar değiştir (sadece bilinen anahtarlar)
#[tauri::command]
pub fn afk_ayar(no: Option<u8>, ayar: Value) -> Value {
    let no = match no_gecerli(no.unwrap_or(1)) {
        Ok(n) => n,
        Err(e) => return json!({ "ok": false, "hata": e }),
    };
    let mut a = ayar_oku(no);
    for k in ["hareket", "baglan", "ye", "dogus", "discord", "uyku", "acilistaBaslat", "hasarBildir", "kacis", "otoVur"] {
        if let Some(v) = ayar.get(k).and_then(|v| v.as_bool()) {
            a[k] = json!(v);
        }
    }
    if let Some(v) = ayar.get("sinirSaat").and_then(|v| v.as_u64()) {
        a["sinirSaat"] = json!(v.min(48));
    }
    if let Some(v) = ayar.get("sunucu").and_then(|v| v.as_str()) {
        let v = v.trim();
        if v.len() <= 255 && !v.chars().any(|c| c.is_whitespace() || c.is_control()) {
            a["sunucu"] = json!(v);
        }
    }
    // Girince çalışacak komutlar: en fazla 5, her biri en fazla 120 karakter
    if let Some(l) = ayar.get("komutlar").and_then(|v| v.as_array()) {
        let k: Vec<String> = l
            .iter()
            .filter_map(|x| x.as_str())
            .map(|x| x.chars().filter(|c| !c.is_control()).take(120).collect::<String>().trim().to_string())
            .filter(|x| !x.is_empty())
            .take(5)
            .collect();
        a["komutlar"] = json!(k);
    }
    // Zamanlayıcı: her gün bas'ta başlat, bit'te durdur ("SS:DD")
    if let Some(z) = ayar.get("zaman") {
        let mut y = a["zaman"].clone();
        if !y.is_object() {
            y = json!({ "acik": false, "bas": "01:00", "bit": "09:00" });
        }
        if let Some(v) = z.get("acik").and_then(|v| v.as_bool()) {
            y["acik"] = json!(v);
        }
        for k in ["bas", "bit"] {
            if let Some(v) = z.get(k).and_then(|v| v.as_str()).filter(|v| saat_gecerli(v)) {
                y[k] = json!(v);
            }
        }
        a["zaman"] = y;
    }
    // AFK'nın adı (sekmede görünür, ör. "Farm AFK"); boş = "AFK 2" gibi
    if let Some(v) = ayar.get("ad").and_then(|v| v.as_str()) {
        let ad: String = v.chars().filter(|c| !c.is_control()).take(24).collect();
        a["ad"] = json!(ad.trim());
    }
    // Hesap: sadece launcher'da kayıtlı bir hesap (boş = launcher'ın açık hesabı)
    if let Some(v) = ayar.get("hesap").and_then(|v| v.as_str()) {
        if v.is_empty() || hesap::uuidler().iter().any(|u| uuid_temiz(u) == uuid_temiz(v)) {
            a["hesap"] = json!(v);
        }
    }
    ayar_yaz(no, &a);
    json!({ "ok": true, "ayar": a })
}

/// Hızlı işlemler: elindekini at, zıpla, eğil, vur, kullan, hotbar'da yuva seç
#[tauri::command]
pub fn afk_eylem(no: u8, eylem: String, arg: Option<String>) -> Value {
    if no_gecerli(no).is_err() || !calisiyor(no) {
        return json!({ "ok": false, "hata": "Bu AFK açık değil." });
    }
    let satir = match eylem.as_str() {
        "at" | "hepsiniAt" | "zipla" | "egil" | "vur" | "kullan" => format!("eylem {eylem}"),
        "yuva" => match arg.as_deref().and_then(|a| a.trim().parse::<u8>().ok()).filter(|n| (1..=9).contains(n)) {
            Some(n) => format!("eylem yuva {n}"),
            None => return json!({ "ok": false, "hata": "Geçersiz yuva." }),
        },
        _ => return json!({ "ok": false, "hata": "Bilinmeyen işlem." }),
    };
    sonuc_json(komut_yaz(no, &satir))
}

/// "+ AFK ekle": boş sıradaki AFK'yı oluşturur (en fazla 3). Hesap ve sunucu sonra seçilir.
#[tauri::command]
pub fn afk_ekle(sunucu: Option<String>, ad: Option<String>) -> Value {
    let ekli = ekli_afklar();
    let Some(no) = (2..=EN_COK).find(|n| !ekli.contains(n)) else {
        return json!({ "ok": false, "hata": format!("En fazla {EN_COK} AFK açılabilir.") });
    };
    let mut a = ayar_oku(no);
    if let Some(s) = sunucu.map(|s| s.trim().to_string()).filter(|s| !s.is_empty() && s.len() <= 255 && !s.chars().any(|c| c.is_whitespace() || c.is_control())) {
        a["sunucu"] = json!(s);
    }
    if let Some(ad) = ad {
        let ad: String = ad.chars().filter(|c| !c.is_control()).take(24).collect();
        a["ad"] = json!(ad.trim());
    }
    ayar_yaz(no, &a);
    json!({ "ok": true, "no": no })
}

/// AFK 2 ya da 3'ü kaldırır (açıksa önce durdurulmalı). Klasörü silinir; AFK 1 kaldırılmaz.
#[tauri::command]
pub fn afk_kaldir(no: u8) -> Value {
    if !(2..=EN_COK).contains(&no) {
        return json!({ "ok": false, "hata": "Bu AFK kaldırılamaz." });
    }
    if calisiyor(no) {
        return json!({ "ok": false, "hata": "Önce bu AFK'yı durdur." });
    }
    let k = klasor(no);
    // Sadece kendi klasörümüz: oyun-verileri/afk-2 ya da afk-3
    if k.parent() != Some(ana_klasor().as_path()) {
        return json!({ "ok": false, "hata": "Klasör bulunamadı." });
    }
    sonuc_json(std::fs::remove_dir_all(&k).h())
}

/// Sunucu şifresi: AFK'nın hesabı + sunucusu için kaydeder (normal oyunla aynı kasa, launcher'ın Şifreler listesinde de görünür)
#[tauri::command]
pub fn afk_sifre(no: u8, sifre: String) -> Value {
    if no_gecerli(no).is_err() {
        return json!({ "ok": false, "hata": "Geçersiz AFK." });
    }
    let hesaplar = hesap::hesaplar();
    let ad = oturum(no).filter(|_| calisiyor(no)).map(|o| metin(&o, "ad")).unwrap_or_else(|| metin(&hesap_bilgisi(no, &hesaplar), "ad"));
    if ad.is_empty() {
        return json!({ "ok": false, "hata": "Önce bu AFK için hesap seç." });
    }
    let sunucu = match secili_sunucu(no, None) {
        Ok(s) => s,
        Err(e) => return json!({ "ok": false, "hata": e }),
    };
    let s = crate::sifre::kaydet(&sunucu, &ad, sifre.trim());
    // AFK açıksa yeni şifre hemen oyuna da gider
    if s.is_ok() && calisiyor(no) {
        let _ = crate::sifre::oyuna_ver(&klasor(no).join("config"), &sunucu, &ad);
    }
    sonuc_json(s)
}

#[tauri::command]
pub async fn afk_discord() -> Value {
    crate::sunucu::afk_discord().await
}

#[cfg(test)]
mod testler {
    use super::*;

    #[test]
    fn canli_durum() {
        let z = simdi_ms();
        assert!(durum_canli(&json!({ "z": z, "baglanti": "bagli" })));
        assert!(durum_canli(&json!({ "z": z, "baglanti": "koptu" })));
        assert!(!durum_canli(&json!({ "z": z, "baglanti": "durdu" })));
        assert!(!durum_canli(&json!({ "z": z.saturating_sub(60_000), "baglanti": "bagli" })));
    }

    #[test]
    fn klasorler() {
        assert_eq!(klasor(1), ana_klasor().join("afk"));
        assert_eq!(klasor(2), ana_klasor().join("afk-2"));
        assert_eq!(klasor(3).parent(), Some(ana_klasor().as_path()));
        assert!(no_gecerli(0).is_err() && no_gecerli(4).is_err() && no_gecerli(3).is_ok());
        assert_eq!(i(1), 0);
        assert_eq!(i(3), 2);
    }

    #[test]
    fn saat_denetimi() {
        assert!(saat_gecerli("01:00") && saat_gecerli("23:59") && saat_gecerli("00:00"));
        assert!(!saat_gecerli("24:00") && !saat_gecerli("1:00") && !saat_gecerli("12:60") && !saat_gecerli("+1:00") && !saat_gecerli("ab:cd"));
        assert!(!durum_canli(&json!({ "z": simdi_ms(), "baglanti": "canAz" })));
    }

    #[test]
    fn adres_karsilastirma() {
        assert_eq!(adres_temiz("Play.Ornek.com:25565"), adres_temiz("play.ornek.com"));
        assert_eq!(adres_temiz(" play.ornek.com. "), "play.ornek.com");
        assert_ne!(adres_temiz("play.ornek.com:25566"), adres_temiz("play.ornek.com"));
        assert_eq!(uuid_temiz("AB-cd"), "abcd");
    }
}
