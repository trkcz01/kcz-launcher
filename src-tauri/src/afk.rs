// KCZ AFK: karakter seçili sunucuda, oyun açılmadan bekler.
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
use tokio::io::{AsyncBufReadExt, BufReader};

/// Hazırlık (indirme/kurulum) sürüyor
static HAZIRLANIYOR: AtomicBool = AtomicBool::new(false);
/// Bu launcher'ın açtığı AFK oyunu hâlâ çalışıyor (durum.json henüz yazılmamış olabilir)
static SUREC_ACIK: AtomicBool = AtomicBool::new(false);
/// İzleme döngüsü çalışıyor
static IZLENIYOR: AtomicBool = AtomicBool::new(false);
/// Oyunun açıldığı an (ms)
static ACILIS_MS: AtomicU64 = AtomicU64::new(0);

/// AFK'nın Fabric API'si (Modrinth). KCZ Client'ın da istediği tek mod.
const FABRIC_API: &str = "P7dR8mSH";
/// AFK oyununun belleği: oyun çizilmediği için 1 GB yeter
const BELLEK: &str = "-Xmx1G";

pub fn klasor() -> PathBuf {
    ana_klasor().join("afk")
}

fn durum_klasoru() -> PathBuf {
    klasor().join("kcz-afk")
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

fn durum_oku() -> Option<Value> {
    json_oku(&durum_klasoru().join("durum.json"))
}

/// Ayarlar: oyun (hareket, baglan, ye, dogus) ve launcher (discord, uyku, sinirSaat, sunucu) birlikte
pub fn ayar_oku() -> Value {
    let mut a = json!({
        "hareket": true, "baglan": true, "ye": true, "dogus": true,
        "discord": true, "uyku": true, "sinirSaat": 0, "acilistaBaslat": false
    });
    if let Some(Value::Object(k)) = json_oku(&durum_klasoru().join("ayar.json")) {
        for (x, v) in k {
            a[x] = v;
        }
    }
    a
}

fn ayar_yaz(a: &Value) {
    let _ = std::fs::create_dir_all(durum_klasoru());
    let _ = std::fs::write(durum_klasoru().join("ayar.json"), serde_json::to_string_pretty(a).unwrap_or_default());
}

fn komut_yaz(satir: &str) -> Sonuc<()> {
    use std::io::Write;
    let _ = std::fs::create_dir_all(durum_klasoru());
    let mut f = std::fs::OpenOptions::new()
        .create(true)
        .append(true)
        .open(durum_klasoru().join("komut.txt"))
        .h()?;
    writeln!(f, "{satir}").h()
}

/// Durum dosyası taze mi (oyun 2 sn'de bir yazar) ve oyun hâlâ içeride mi
fn durum_canli(d: &Value) -> bool {
    let z = d["z"].as_u64().unwrap_or(0);
    let baglanti = d["baglanti"].as_str().unwrap_or("");
    simdi_ms().saturating_sub(z) < 15_000 && !matches!(baglanti, "kapandi" | "durdu" | "baskaYerden")
}

/// AFK açık mı (bu launcher açtıysa ya da önceki launcher'dan kalmış ve hâlâ çalışıyorsa)
pub fn calisiyor() -> bool {
    SUREC_ACIK.load(Ordering::SeqCst) || durum_oku().is_some_and(|d| durum_canli(&d))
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

/// OYNA bu hesapla bu sunucuya girecek: AFK aynı hesapla aynı sunucudaysa çakışır (sunucu birini atar)
pub fn cakisiyor(hedef: Option<&str>, hesap_uuid: &str) -> bool {
    let Some(h) = hedef.filter(|h| !h.trim().is_empty()) else { return false };
    if !calisiyor() {
        return false;
    }
    match json_oku(&durum_klasoru().join("oturum.json")) {
        Some(o) => uuid_temiz(&metin(&o, "hesap")) == uuid_temiz(hesap_uuid) && adres_temiz(&metin(&o, "sunucu")) == adres_temiz(h),
        // Hangi hesapla açıldığı bilinmiyorsa (eski oturum) güvenli taraf: çakışıyor say
        None => true,
    }
}

fn kurulu_surum() -> Option<String> {
    std::fs::read_to_string(klasor().join(".kcz-afk-kurulu"))
        .ok()
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty() && klasor().join("mods").join("kcz-client.jar").exists())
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

fn secili_sunucu(istenen: Option<String>) -> Sonuc<String> {
    let s = istenen
        .filter(|s| !s.trim().is_empty())
        .or_else(|| ayar_oku()["sunucu"].as_str().map(String::from).filter(|s| !s.is_empty()))
        .or_else(|| Some(ayarlar::getir().secili_sunucu).filter(|s| !s.is_empty()))
        .ok_or("Önce AFK kalacağın sunucuyu seç.")?;
    let s = s.trim().to_string();
    if s.len() > 255 || s.chars().any(|c| c.is_whitespace() || c.is_control()) {
        return Err("Sunucu adresi geçersiz.".into());
    }
    Ok(s)
}

fn ilerleme(yuzde: u64, metin: &str) {
    gonder("afk", json!({ "tur": "ilerleme", "yuzde": yuzde, "metin": metin }));
}

struct Hazir {
    vanilla: Value,
    java: PathBuf,
    cocuk: Value,
}

/// Sürüm, Java, Fabric, Fabric API ve KCZ Client'ı AFK klasörüne hazırlar ("Ekle" ve her başlatma)
async fn hazirla(mc: &str) -> Sonuc<Hazir> {
    ilerleme(5, "Minecraft hazırlanıyor…");
    let (vanilla, java) = oyun::surum_ve_java(mc).await?;
    ilerleme(55, "Fabric hazırlanıyor…");
    let Some(yukleyici::Ek::Profil(cocuk)) = yukleyici::hazirla("fabric", mc).await else {
        return Err("Fabric hazırlanamadı. İnternetini kontrol edip tekrar dene.".into());
    };
    ilerleme(75, "KCZ AFK hazırlanıyor…");
    let jar = istemci::jar_bul(mc).ok_or("KCZ AFK bu sürümde yok.")?;
    let kaynak = performans::klasor_hazirla("kcz-istemci", vec![vec![FABRIC_API]], mc, "fabric", Some("KCZ AFK hazırlanıyor…")).await;

    // AFK'nın mods klasörü: sadece Fabric API + KCZ Client (kullanıcının modları buraya gelmez)
    let mods = klasor().join("mods");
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
    let _ = std::fs::write(klasor().join(".kcz-afk-kurulu"), mc);
    ilerleme(95, "Hazır");
    Ok(Hazir { vanilla, java, cocuk })
}

/// AFK oyununun ayarları: en düşük görüntü, ses kapalı, pencere arkadayken duraklamasın. Kullanıcının dilini alır.
fn oyun_ayarlari() {
    let yol = klasor().join("options.txt");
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

pub async fn baslat(istenen: Option<String>) -> Sonuc<()> {
    if calisiyor() {
        return Err("KCZ AFK zaten açık.".into());
    }
    let _k = Hazirlik::al()?;
    let sunucu = secili_sunucu(istenen)?;
    let mc = surum_sec(&sunucu)?;
    let Some(yetki) = hesap::yetki().await else {
        return Err("Önce hesabınla giriş yap.".into());
    };
    // Oyun bu hesapla aynı sunucuda açıksa AFK girince sunucu oyundakini atar
    if oyun::hesabin_sunucusu(&yetki.uuid).is_some_and(|s| adres_temiz(&s) == adres_temiz(&sunucu)) {
        return Err("Bu hesapla şu an bu sunucuda oynuyorsun. AFK'yı başka bir sunucuda başlat ya da oyundan çıkınca dene.".into());
    }
    let h = hazirla(&mc).await?;
    ilerleme(97, "Sunucuya bağlanılıyor…");

    let kok = kurulum_klasoru();
    let kutuphane_kok = kok.join("libraries");
    let oyun_dizini = klasor();
    let durum_dizini = durum_klasoru();
    std::fs::create_dir_all(&durum_dizini).h()?;
    for f in ["durum.json", "komut.txt"] {
        let _ = std::fs::remove_file(durum_dizini.join(f));
    }
    let mut a = ayar_oku();
    a["sunucu"] = json!(sunucu);
    ayar_yaz(&a);
    let _ = std::fs::write(
        durum_dizini.join("oturum.json"),
        json!({ "hesap": yetki.uuid, "ad": yetki.ad, "sunucu": sunucu }).to_string(),
    );
    oyun_ayarlari();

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
    log(format!("KCZ AFK başlatılıyor ({sunucu}, {mc}): {} {}", h.java.display(), gosterilen.join(" ")));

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
    SUREC_ACIK.store(true, Ordering::SeqCst);
    ACILIS_MS.store(simdi_ms(), Ordering::SeqCst);
    gonder("afk", json!({ "tur": "acildi", "sunucu": sunucu, "surum": mc }));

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
        SUREC_ACIK.store(false, Ordering::SeqCst);
        log(format!("KCZ AFK kapandı (kod {kod})."));
        gonder("afk", json!({ "tur": "kapandi", "kod": kod, "durum": durum_oku() }));
    });
    izle();
    Ok(())
}

/// "Ekle · tek tık": AFK'yı başlatmadan indirip hazırlar
pub async fn kur(istenen: Option<String>) -> Sonuc<String> {
    let _k = Hazirlik::al()?;
    let mc = match secili_sunucu(istenen) {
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
    hazirla(&mc).await?;
    gonder("afk", json!({ "tur": "kuruldu", "surum": mc }));
    Ok(mc)
}

/// AFK'yı durdurur: önce oyuna "dur" der (sunucudan düzgün çıkar), 20 sn'de kapanmazsa işlemi kapatır
pub async fn durdur() -> Sonuc<()> {
    if !calisiyor() {
        return Ok(());
    }
    let _ = komut_yaz("dur");
    for _ in 0..40 {
        tokio::time::sleep(std::time::Duration::from_millis(500)).await;
        if !calisiyor() {
            return Ok(());
        }
    }
    let pid = std::fs::read_to_string(durum_klasoru().join("pid"))
        .ok()
        .and_then(|s| s.trim().parse::<u32>().ok())
        .unwrap_or(0);
    if pid > 0 {
        log(format!("KCZ AFK cevap vermedi, kapatılıyor (pid {pid})."));
        surec_kapat(pid);
    }
    let _ = std::fs::remove_file(durum_klasoru().join("durum.json"));
    SUREC_ACIK.store(false, Ordering::SeqCst);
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
    if calisiyor() {
        log("Önceki oturumdan kalan KCZ AFK çalışıyor, izleniyor.");
        izle();
    }
}

fn izle() {
    if IZLENIYOR.swap(true, Ordering::SeqCst) {
        return;
    }
    tauri::async_runtime::spawn(async {
        let uyku = UykuEngeli::yeni();
        let mut olmeyen = 0u32;
        let bildirilen_yol = durum_klasoru().join("bildirilen");
        loop {
            tokio::time::sleep(std::time::Duration::from_secs(2)).await;
            let a = ayar_oku();
            uyku.ayarla(a["uyku"].as_bool().unwrap_or(true));
            let d = durum_oku();
            if let Some(d) = &d {
                gonder("afk", json!({ "tur": "durum", "durum": d, "calisiyor": calisiyor() }));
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
                    log(format!("KCZ AFK {saat} saat doldu, durduruluyor."));
                    let _ = komut_yaz("dur");
                }
            }
            // Oyun açılırken durum dosyası bir süre olmayabilir: 3 dakika bekle
            let acilis_yeni = simdi_ms().saturating_sub(ACILIS_MS.load(Ordering::SeqCst)) < 180_000;
            if calisiyor() || (acilis_yeni && SUREC_ACIK.load(Ordering::SeqCst)) {
                olmeyen = 0;
            } else {
                olmeyen += 1;
                if olmeyen >= 3 {
                    break;
                }
            }
        }
        drop(uyku);
        IZLENIYOR.store(false, Ordering::SeqCst);
        gonder("afk", json!({ "tur": "bitti", "durum": durum_oku() }));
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

#[tauri::command]
pub async fn afk_bilgi() -> Value {
    let a = ayar_oku();
    let sunucu = secili_sunucu(None).ok();
    let surum = sunucu.as_deref().map(surum_sec);
    let (surum, surum_hatasi) = match surum {
        Some(Ok(s)) => (Some(s), None),
        Some(Err(e)) => (None, Some(e)),
        None => (None, None),
    };
    json!({
        "kurulu": kurulu_surum(),
        "calisiyor": calisiyor(),
        "hazirlaniyor": HAZIRLANIYOR.load(Ordering::SeqCst),
        "durum": durum_oku(),
        "ayar": a,
        "sunucu": sunucu,
        "surum": surum,
        "surumHatasi": surum_hatasi,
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
pub async fn afk_baslat(sunucu: Option<String>) -> Value {
    let s = baslat(sunucu).await;
    if let Err(e) = &s {
        log(format!("KCZ AFK başlatılamadı: {e}"));
        gonder("afk", json!({ "tur": "hata", "hata": e }));
    }
    sonuc_json(s)
}

#[tauri::command]
pub async fn afk_durdur() -> Value {
    sonuc_json(durdur().await)
}

#[tauri::command]
pub fn afk_sohbet(metin: String) -> Value {
    let m: String = metin.chars().filter(|c| !c.is_control()).take(256).collect();
    let m = m.trim().to_string();
    if m.is_empty() {
        return json!({ "ok": false, "hata": "Boş mesaj gönderilemez." });
    }
    if !calisiyor() {
        return json!({ "ok": false, "hata": "AFK açık değil." });
    }
    sonuc_json(komut_yaz(&format!("sohbet {m}")))
}

/// Ayar değiştir (sadece bilinen anahtarlar)
#[tauri::command]
pub fn afk_ayar(ayar: Value) -> Value {
    let mut a = ayar_oku();
    for k in ["hareket", "baglan", "ye", "dogus", "discord", "uyku", "acilistaBaslat"] {
        if let Some(v) = ayar.get(k).and_then(|v| v.as_bool()) {
            a[k] = json!(v);
        }
    }
    if let Some(v) = ayar.get("sinirSaat").and_then(|v| v.as_u64()) {
        a["sinirSaat"] = json!(v.min(48));
    }
    if let Some(v) = ayar.get("sunucu").and_then(|v| v.as_str()) {
        a["sunucu"] = json!(v.trim());
    }
    ayar_yaz(&a);
    json!({ "ok": true, "ayar": a })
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
    fn adres_karsilastirma() {
        assert_eq!(adres_temiz("Play.Ornek.com:25565"), adres_temiz("play.ornek.com"));
        assert_eq!(adres_temiz(" play.ornek.com. "), "play.ornek.com");
        assert_ne!(adres_temiz("play.ornek.com:25566"), adres_temiz("play.ornek.com"));
        assert_eq!(uuid_temiz("AB-cd"), "abcd");
    }
}
