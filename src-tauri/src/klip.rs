// Klip kaydı (Windows): oyun açıkken ekran, ekran kartının kodlayıcısıyla (NVIDIA NVENC / AMD AMF;
// yoksa Windows'un kodlayıcısı ya da işlemci) 2 sn'lik parçalar halinde diske yazılır, en eskisinin
// üstüne yazılarak hep son ~N sn tutulur. Oyunda F8 (KCZ Client) ya da launcher'daki düğme son N sn'yi
// tek mp4 yapar ve oyunun sesini (klip_ses.rs) ekler. Klipler: Videolar\KCZ Klipler.
//
// Zaman: FFmpeg kare zamanlarını "RTCTIME - K" yapar (K = FFmpeg'in başlatıldığı an, µs). Parça listesindeki
// (liste.csv) başlangıç/bitiş saniyeleri bu yüzden K'ya göredir; ses de aynı saatle tutulur.
use crate::ortak::*;
use serde_json::{json, Value};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::{LazyLock, Mutex};
use std::time::{Duration, Instant};

/// Oyunun süreç kimliği (sadece oyunun sesini almak için); oyun.rs yazar
pub static OYUN_PID: AtomicU32 = AtomicU32::new(0);
static OYUN_ACIK: AtomicBool = AtomicBool::new(false);
/// Kayıt döngüsü çalışsın mı
static ISTENEN: AtomicBool = AtomicBool::new(false);
static DONGU: AtomicBool = AtomicBool::new(false);
/// Oyuna gösterilecek bildirimler (köprü alır)
static BILDIRIMLER: LazyLock<Mutex<Vec<String>>> = LazyLock::new(|| Mutex::new(vec![]));
static KAYDEDILIYOR: AtomicBool = AtomicBool::new(false);

const PARCA_SN: u32 = 2;

/// 1970'ten beri mikrosaniye (FFmpeg'in RTCTIME'ı ve klip sesi aynı saati kullanır)
fn simdi_us() -> i64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_micros() as i64).unwrap_or(0)
}

#[derive(Default)]
struct Durum {
    calisiyor: bool,
    k_us: i64,
    klasor: PathBuf,
    kodlayici: String,
    sure: u32,
    #[cfg(windows)]
    ses: Option<crate::klip_ses::SesKaydi>,
    hata: String,
}

static DURUM: LazyLock<Mutex<Durum>> = LazyLock::new(|| Mutex::new(Durum::default()));

/* ---------- Klasörler ---------- */
fn tampon_klasoru() -> PathBuf {
    ana_klasor().join("klip-tampon")
}

fn resim_klasoru() -> PathBuf {
    ana_klasor().join("klip-resim")
}

/// Kliplerin kaydedildiği yer: Videolar\KCZ Klipler
pub fn klip_klasoru() -> PathBuf {
    let k = videolar().map(|v| v.join("KCZ Klipler")).unwrap_or_else(|| oyun_klasoru().join("klipler"));
    let _ = std::fs::create_dir_all(&k);
    k
}

#[cfg(windows)]
fn videolar() -> Option<PathBuf> {
    use windows::Win32::System::Com::CoTaskMemFree;
    use windows::Win32::UI::Shell::{FOLDERID_Videos, SHGetKnownFolderPath, KNOWN_FOLDER_FLAG};
    unsafe {
        let p = SHGetKnownFolderPath(&FOLDERID_Videos, KNOWN_FOLDER_FLAG(0), None).ok()?;
        let s = p.to_string().ok();
        CoTaskMemFree(Some(p.0 as *const core::ffi::c_void));
        s.map(PathBuf::from).filter(|y| y.is_dir())
    }
    .or_else(|| std::env::var("USERPROFILE").ok().map(|u| PathBuf::from(u).join("Videos")).filter(|y| y.is_dir()))
}

#[cfg(not(windows))]
fn videolar() -> Option<PathBuf> {
    None
}

/* ---------- FFmpeg ---------- */
fn ffmpeg_adi() -> &'static str {
    if cfg!(windows) {
        "ffmpeg.exe"
    } else {
        "ffmpeg"
    }
}

/// Ekran yakalama (ddagrab) olan FFmpeg mi? (Sonuç dosya yoluna göre saklanır)
fn yakalayabilir(yol: &Path) -> bool {
    static BILINEN: LazyLock<Mutex<std::collections::HashMap<PathBuf, bool>>> = LazyLock::new(Default::default);
    if let Some(v) = BILINEN.lock().unwrap().get(yol) {
        return *v;
    }
    let mut k = std::process::Command::new(yol);
    k.args(["-hide_banner", "-h", "filter=ddagrab"]).stdin(std::process::Stdio::null());
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        k.creation_flags(PENCERESIZ);
    }
    let var = k
        .output()
        .map(|o| o.status.success() && String::from_utf8_lossy(&o.stdout).contains("ddagrab"))
        .unwrap_or(false);
    BILINEN.lock().unwrap().insert(yol.to_path_buf(), var);
    var
}

/// Kullanılacak FFmpeg: launcher'ın indirdiği, KCZ Editör'ünki ya da bilgisayarda kurulu olan
pub fn ffmpeg_yolu() -> Option<PathBuf> {
    let mut adaylar = vec![ana_klasor().join("ffmpeg").join(ffmpeg_adi())];
    if let Some((exe, _)) = editor_bul() {
        if let Some(k) = exe.parent() {
            adaylar.push(k.join("ffmpeg").join(ffmpeg_adi()));
        }
    }
    if let Some(yol) = std::env::var_os("PATH") {
        for k in std::env::split_paths(&yol) {
            adaylar.push(k.join(ffmpeg_adi()));
        }
    }
    adaylar.into_iter().find(|y| y.is_file() && yakalayabilir(y))
}

fn ilerleme_gonder(yuzde: u64, metin: &str) {
    gonder("klip-ilerleme", json!({ "yuzde": yuzde, "metin": metin }));
}

/// FFmpeg yoksa indirir (BtbN derlemesi, ~85 MB, sadece bir kere)
pub async fn ffmpeg_hazirla() -> Sonuc<PathBuf> {
    if let Some(y) = ffmpeg_yolu() {
        return Ok(y);
    }
    if !cfg!(windows) {
        return Err("Klip kaydı şimdilik sadece Windows'ta var.".into());
    }
    ilerleme_gonder(0, "Klip kaydı için FFmpeg indiriliyor (sadece bir kere)…");
    let surum = json_al("https://api.github.com/repos/BtbN/FFmpeg-Builds/releases/latest").await?;
    let dosyalar = surum["assets"].as_array().cloned().unwrap_or_default();
    let uygun = |x: &Value| {
        let ad = metin(x, "name");
        ad.ends_with(".zip") && ad.contains("win64-gpl-shared")
    };
    // Önce kararlı sürüm (ffmpeg-n…), yoksa en yenisi
    let secilen = dosyalar
        .iter()
        .filter(|x| uygun(x) && metin(x, "name").starts_with("ffmpeg-n"))
        .max_by_key(|x| metin(x, "name"))
        .or_else(|| dosyalar.iter().find(|x| uygun(x)))
        .ok_or("FFmpeg indirme adresi bulunamadı.")?;
    let adres = metin(secilen, "browser_download_url");
    let boyut = secilen["size"].as_u64();
    let zip = ana_klasor().join("ffmpeg-indir.zip");
    let mut son = Instant::now();
    indir(&adres, &zip, None, boyut, |inen, toplam| {
        if toplam > 0 && son.elapsed().as_millis() > 200 {
            son = Instant::now();
            ilerleme_gonder(inen * 100 / toplam, "Klip kaydı için FFmpeg indiriliyor (sadece bir kere)…");
        }
    })
    .await?;
    ilerleme_gonder(100, "FFmpeg kuruluyor…");
    let hedef = ana_klasor().join("ffmpeg");
    let z = zip.clone();
    let h = hedef.clone();
    tokio::task::spawn_blocking(move || bin_ac(&z, &h)).await.h()??;
    let _ = std::fs::remove_file(&zip);
    let yol = hedef.join(ffmpeg_adi());
    if yol.is_file() && yakalayabilir(&yol) {
        ilerleme_gonder(100, "FFmpeg hazır.");
        Ok(yol)
    } else {
        Err("FFmpeg kurulamadı.".into())
    }
}

/// Zip içindeki bin klasörünü (ffmpeg.exe + dll'ler) hedefe açar
fn bin_ac(zip: &Path, hedef: &Path) -> Sonuc<()> {
    let _ = std::fs::remove_dir_all(hedef);
    std::fs::create_dir_all(hedef).h()?;
    let f = std::fs::File::open(zip).h()?;
    let mut arsiv = zip::ZipArchive::new(f).h()?;
    for i in 0..arsiv.len() {
        let mut girdi = arsiv.by_index(i).h()?;
        let Some(yol) = girdi.enclosed_name() else { continue };
        let parcalar: Vec<String> = yol.components().map(|c| c.as_os_str().to_string_lossy().to_string()).collect();
        // …/bin/dosya
        if girdi.is_dir() || parcalar.len() < 2 || parcalar[parcalar.len() - 2] != "bin" {
            continue;
        }
        let ad = &parcalar[parcalar.len() - 1];
        let mut cikti = std::fs::File::create(hedef.join(ad)).h()?;
        std::io::copy(&mut girdi, &mut cikti).h()?;
    }
    Ok(())
}

/* ---------- Kodlayıcılar ---------- */
struct Kodlayici {
    ad: &'static str,
    fps: u32,
    /// ddagrab'dan sonra eklenecek süzgeçler (ekran kartı belleğinden indirme vb.)
    suzgec: &'static str,
    arg: &'static [&'static str],
}

const KODLAYICILAR: &[Kodlayici] = &[
    Kodlayici {
        ad: "NVIDIA NVENC",
        fps: 60,
        suzgec: "",
        arg: &[
            "-c:v", "h264_nvenc", "-preset", "p4", "-tune", "ll", "-rc", "vbr", "-cq", "23", "-b:v", "0", "-maxrate", "30M",
            "-bufsize", "60M", "-bf", "0", "-forced-idr", "1",
        ],
    },
    Kodlayici {
        ad: "AMD AMF",
        fps: 60,
        suzgec: "",
        arg: &["-c:v", "h264_amf", "-usage", "lowlatency", "-quality", "speed", "-rc", "cqp", "-qp_i", "21", "-qp_p", "23", "-bf", "0"],
    },
    Kodlayici {
        ad: "Windows (Media Foundation)",
        fps: 60,
        suzgec: ",hwdownload,format=bgra",
        arg: &["-c:v", "h264_mf", "-hw_encoding", "1", "-b:v", "16M", "-pix_fmt", "nv12"],
    },
    Kodlayici {
        ad: "işlemci (x264)",
        fps: 30,
        suzgec: ",hwdownload,format=bgra",
        arg: &["-c:v", "libx264", "-preset", "ultrafast", "-tune", "zerolatency", "-crf", "23", "-pix_fmt", "yuv420p"],
    },
];

fn parca_sayisi(sure: u32) -> u32 {
    sure / PARCA_SN + 8
}

fn ffmpeg_argumanlari(kod: &Kodlayici, k_us: i64, sure: u32) -> Vec<String> {
    let girdi = format!("ddagrab=output_idx=0:framerate={}{},setpts=RTCTIME-{k_us}", kod.fps, kod.suzgec);
    let parca = parca_sayisi(sure).to_string();
    let mut a: Vec<String> = ["-hide_banner", "-nostats", "-loglevel", "error", "-copyts", "-f", "lavfi", "-i"]
        .iter()
        .map(|s| s.to_string())
        .collect();
    a.push(girdi);
    a.extend(kod.arg.iter().map(|s| s.to_string()));
    a.extend(
        [
            "-g".to_string(),
            (kod.fps * PARCA_SN).to_string(),
            "-force_key_frames".into(),
            format!("expr:gte(t,n_forced*{PARCA_SN})"),
            "-f".into(),
            "segment".into(),
            "-segment_time".into(),
            PARCA_SN.to_string(),
            "-segment_wrap".into(),
            parca.clone(),
            "-segment_list".into(),
            "liste.csv".into(),
            "-segment_list_type".into(),
            "csv".into(),
            "-segment_list_size".into(),
            parca,
            "-reset_timestamps".into(),
            "1".into(),
            "-segment_format".into(),
            "mpegts".into(),
            "parca%03d.ts".into(),
        ]
        .into_iter(),
    );
    a
}

/* ---------- Süreç: launcher kapanınca FFmpeg de kapansın ---------- */
#[cfg(windows)]
fn ise_bagla(cocuk: &std::process::Child) {
    use std::os::windows::io::AsRawHandle;
    use windows::Win32::Foundation::HANDLE;
    use windows::Win32::System::JobObjects::*;
    // Launcher (çökse bile) kapanınca iş nesnesi kapanır, içindeki FFmpeg de sonlanır
    static IS: LazyLock<usize> = LazyLock::new(|| unsafe {
        let Ok(is) = CreateJobObjectW(None, windows::core::PCWSTR::null()) else { return 0 };
        let mut bilgi = JOBOBJECT_EXTENDED_LIMIT_INFORMATION::default();
        bilgi.BasicLimitInformation.LimitFlags = JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE;
        let _ = SetInformationJobObject(
            is,
            JobObjectExtendedLimitInformation,
            &bilgi as *const _ as *const core::ffi::c_void,
            std::mem::size_of::<JOBOBJECT_EXTENDED_LIMIT_INFORMATION>() as u32,
        );
        is.0 as usize
    });
    if *IS != 0 {
        unsafe {
            let _ = AssignProcessToJobObject(HANDLE(*IS as *mut core::ffi::c_void), HANDLE(cocuk.as_raw_handle()));
        }
    }
}

fn klasoru_temizle(k: &Path) {
    if let Ok(o) = std::fs::read_dir(k) {
        for g in o.flatten() {
            let _ = std::fs::remove_file(g.path());
        }
    }
}

/// FFmpeg'i başlatır; ilk parça yazılmaya başladıysa çalışan süreci döner
fn ffmpeg_baslat(ffmpeg: &Path, kod: &Kodlayici, sure: u32, klasor: &Path) -> Result<(std::process::Child, i64), String> {
    use std::process::Stdio;
    klasoru_temizle(klasor);
    let kayit = std::fs::File::create(klasor.join("ffmpeg.log")).h()?;
    let k_us = simdi_us();
    let mut k = std::process::Command::new(ffmpeg);
    k.args(ffmpeg_argumanlari(kod, k_us, sure))
        .current_dir(klasor)
        .stdin(Stdio::piped())
        .stdout(Stdio::null())
        .stderr(Stdio::from(kayit));
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        // Konsol açılmasın, oyunla yarışmasın (normalin altı öncelik)
        k.creation_flags(PENCERESIZ | 0x0000_4000);
    }
    let mut cocuk = k.spawn().map_err(|e| format!("FFmpeg başlatılamadı: {e}"))?;
    #[cfg(windows)]
    ise_bagla(&cocuk);
    // 4 sn içinde kapanmadıysa ve ilk parça yazılıyorsa çalışıyor demektir
    let bas = Instant::now();
    while bas.elapsed() < Duration::from_secs(4) {
        std::thread::sleep(Duration::from_millis(250));
        if let Ok(Some(_)) = cocuk.try_wait() {
            let neden = std::fs::read_to_string(klasor.join("ffmpeg.log")).unwrap_or_default();
            let neden = neden.lines().rev().find(|l| !l.trim().is_empty()).unwrap_or("").to_string();
            return Err(format!("{} çalışmadı: {}", kod.ad, neden));
        }
    }
    let yaziliyor = std::fs::metadata(klasor.join("parca000.ts")).map(|m| m.len() > 0).unwrap_or(false);
    if !yaziliyor {
        let _ = cocuk.kill();
        let _ = cocuk.wait();
        return Err(format!("{} görüntü yazmadı.", kod.ad));
    }
    Ok((cocuk, k_us))
}

fn ffmpeg_durdur(mut cocuk: std::process::Child) {
    use std::io::Write;
    // "q" FFmpeg'i düzgün kapatır; kapanmazsa zorla
    if let Some(mut girdi) = cocuk.stdin.take() {
        let _ = girdi.write_all(b"q");
    }
    let bas = Instant::now();
    while bas.elapsed() < Duration::from_secs(3) {
        if let Ok(Some(_)) = cocuk.try_wait() {
            return;
        }
        std::thread::sleep(Duration::from_millis(100));
    }
    let _ = cocuk.kill();
    let _ = cocuk.wait();
}

/// Kayıt döngüsü: kodlayıcıyı seçer, FFmpeg kapanırsa yeniden başlatır, istenmeyince durdurur
fn dongu() {
    if DONGU.swap(true, Ordering::SeqCst) {
        return;
    }
    std::thread::Builder::new()
        .name("klip-kayit".into())
        .spawn(|| {
            let klasor = tampon_klasoru();
            let _ = std::fs::create_dir_all(&klasor);
            let mut secili: Option<usize> = None;
            let mut yeniden = 0u32;
            while ISTENEN.load(Ordering::SeqCst) {
                let Some(ffmpeg) = ffmpeg_yolu() else {
                    DURUM.lock().unwrap().hata = "FFmpeg yok: Ayarlar > Oyun > Klip kaydı'ndan indir.".into();
                    log("Klip kaydı başlamadı: FFmpeg bulunamadı.");
                    break;
                };
                let a = crate::ayarlar::getir();
                let sure = a.klip_sure;
                // Önce daha önce çalışan kodlayıcı, yoksa sırayla hepsi
                let sira: Vec<usize> = match secili {
                    Some(i) => vec![i],
                    None => (0..KODLAYICILAR.len()).collect(),
                };
                let mut calisan = None;
                let mut hatalar = vec![];
                for i in sira {
                    match ffmpeg_baslat(&ffmpeg, &KODLAYICILAR[i], sure, &klasor) {
                        Ok(c) => {
                            calisan = Some((i, c));
                            break;
                        }
                        Err(e) => hatalar.push(e),
                    }
                }
                let Some((i, (cocuk, k_us))) = calisan else {
                    let h = hatalar.join(" / ");
                    log(format!("Klip kaydı başlamadı: {h}"));
                    DURUM.lock().unwrap().hata = format!("Ekran kaydı başlamadı: {h}");
                    if secili.is_some() && yeniden < 3 {
                        // Daha önce çalışan kodlayıcı şimdi açılmadı: hepsini baştan dene
                        secili = None;
                        yeniden += 1;
                        continue;
                    }
                    break;
                };
                secili = Some(i);
                log(format!("Klip kaydı başladı ({}, son {sure} sn tutuluyor).", KODLAYICILAR[i].ad));
                #[cfg(windows)]
                let ses = if a.klip_ses {
                    let pid = OYUN_PID.load(Ordering::SeqCst);
                    Some(crate::klip_ses::SesKaydi::baslat((pid != 0).then_some(pid)))
                } else {
                    None
                };
                {
                    let mut d = DURUM.lock().unwrap();
                    d.calisiyor = true;
                    d.k_us = k_us;
                    d.klasor = klasor.clone();
                    d.kodlayici = KODLAYICILAR[i].ad.to_string();
                    d.sure = sure;
                    d.hata.clear();
                    #[cfg(windows)]
                    {
                        d.ses = ses;
                    }
                }
                gonder("klip-durum", durum_json());
                let mut cocuk = cocuk;
                let mut kapandi = false;
                while ISTENEN.load(Ordering::SeqCst) {
                    std::thread::sleep(Duration::from_millis(500));
                    if let Ok(Some(_)) = cocuk.try_wait() {
                        kapandi = true;
                        break;
                    }
                    // Ayarda süre ya da ses değiştiyse yeniden kur
                    let y = crate::ayarlar::getir();
                    let d = DURUM.lock().unwrap();
                    #[cfg(windows)]
                    let ses_farkli = y.klip_ses != d.ses.is_some();
                    #[cfg(not(windows))]
                    let ses_farkli = false;
                    if y.klip_sure != d.sure || ses_farkli {
                        break;
                    }
                }
                // Kaydetme sürerken parçalar silinmesin
                while KAYDEDILIYOR.load(Ordering::SeqCst) {
                    std::thread::sleep(Duration::from_millis(100));
                }
                {
                    let mut d = DURUM.lock().unwrap();
                    d.calisiyor = false;
                    #[cfg(windows)]
                    {
                        d.ses = None;
                    }
                }
                if kapandi {
                    let neden = std::fs::read_to_string(klasor.join("ffmpeg.log")).unwrap_or_default();
                    log(format!("Klip kaydı durdu, yeniden başlatılıyor. {}", neden.lines().last().unwrap_or("")));
                    yeniden += 1;
                    if yeniden > 20 {
                        DURUM.lock().unwrap().hata = "Ekran kaydı sürekli kapanıyor.".into();
                        break;
                    }
                    std::thread::sleep(Duration::from_secs(2));
                } else {
                    ffmpeg_durdur(cocuk);
                }
            }
            {
                let mut d = DURUM.lock().unwrap();
                d.calisiyor = false;
                #[cfg(windows)]
                {
                    d.ses = None;
                }
            }
            klasoru_temizle(&klasor);
            DONGU.store(false, Ordering::SeqCst);
            gonder("klip-durum", durum_json());
            // Bu arada yeniden istendiyse (oyun hemen tekrar açıldı) baştan başla
            if ISTENEN.load(Ordering::SeqCst) {
                dongu();
            }
        })
        .ok();
}

/* ---------- Oyun ve ayar olayları ---------- */
fn uygula() {
    let istenen = cfg!(windows) && OYUN_ACIK.load(Ordering::SeqCst) && crate::ayarlar::getir().klip;
    ISTENEN.store(istenen, Ordering::SeqCst);
    if istenen {
        dongu();
    }
}

pub fn oyun_acildi() {
    OYUN_ACIK.store(true, Ordering::SeqCst);
    uygula();
}

pub fn oyun_kapandi() {
    OYUN_ACIK.store(false, Ordering::SeqCst);
    OYUN_PID.store(0, Ordering::SeqCst);
    uygula();
}

pub fn ayar_degisti() {
    uygula();
}

/* ---------- Oyuna bildirim ---------- */
fn bildir(m: impl Into<String>) {
    BILDIRIMLER.lock().unwrap().push(m.into());
}

pub fn bildirimleri_al() -> Vec<String> {
    std::mem::take(&mut *BILDIRIMLER.lock().unwrap())
}

pub fn bildirim_var() -> bool {
    !BILDIRIMLER.lock().unwrap().is_empty()
}

/// Oyundaki bildirim, launcher'da seçili dilde (tr, en, az, de)
fn dilde(tr: String, en: String, az: String, de: String) -> String {
    match crate::ayarlar::getir().dil.as_str() {
        "en" => en,
        "az" => az,
        "de" => de,
        _ => tr,
    }
}

/// Oyundaki F8: kaydeder ve sonucu oyuna bildirir
pub async fn oyundan_kaydet() {
    if !crate::ayarlar::getir().klip {
        bildir(dilde(
            "Klip kaydı kapalı. Launcher'da Ayarlar > Oyun > Klip kaydı'nı aç.".into(),
            "Clip recording is off. Turn it on in the launcher: Settings > Game > Clip recording.".into(),
            "Klip yazısı bağlıdır. Launcher-də Ayarlar > Oyun > Klip yazısı-nı aç.".into(),
            "Clip-Aufnahme ist aus. Im Launcher einschalten: Einstellungen > Spiel > Clip-Aufnahme.".into(),
        ));
        return;
    }
    match kaydet().await {
        Ok(v) => {
            let sn = v["sure"].as_f64().unwrap_or(0.0).round() as u64;
            bildir(dilde(
                format!("Klip kaydedildi ({sn} sn). Launcher'da: Ekran görüntüleri > Klipler"),
                format!("Clip saved ({sn} s). In the launcher: Screenshots > Clips"),
                format!("Klip yazıldı ({sn} san). Launcher-də: Ekran görüntüləri > Kliplər"),
                format!("Clip gespeichert ({sn} s). Im Launcher: Screenshots > Clips"),
            ));
            gonder("klip-yeni", v);
        }
        Err(e) => bildir(dilde(
            format!("Klip kaydedilemedi: {e}"),
            format!("Couldn't save the clip: {e}"),
            format!("Klip yazıla bilmədi: {e}"),
            format!("Clip konnte nicht gespeichert werden: {e}"),
        )),
    }
}

/* ---------- Kaydetme ---------- */
struct Parca {
    dosya: String,
    bas: f64,
    bit: f64,
}

fn liste_oku(klasor: &Path) -> Vec<Parca> {
    let Ok(m) = std::fs::read_to_string(klasor.join("liste.csv")) else { return vec![] };
    let mut v: Vec<Parca> = m
        .lines()
        .filter_map(|l| {
            let p: Vec<&str> = l.trim().split(',').collect();
            if p.len() < 3 {
                return None;
            }
            Some(Parca { dosya: p[0].to_string(), bas: p[1].parse().ok()?, bit: p[2].parse().ok()? })
        })
        .filter(|p| p.bit > p.bas && klasor.join(&p.dosya).is_file())
        .collect();
    v.sort_by(|a, b| a.bas.total_cmp(&b.bas));
    v
}

struct KaydetmeKilidi;
impl Drop for KaydetmeKilidi {
    fn drop(&mut self) {
        KAYDEDILIYOR.store(false, Ordering::SeqCst);
    }
}

/// Son N sn'yi mp4 yapar. Dönen: { ad, sure, boyut }
pub async fn kaydet() -> Sonuc<Value> {
    if KAYDEDILIYOR.swap(true, Ordering::SeqCst) {
        return Err("Bir klip zaten kaydediliyor.".into());
    }
    let _kilit = KaydetmeKilidi;
    let istek_us = simdi_us();
    let (k_us, klasor, sure) = {
        let d = DURUM.lock().unwrap();
        if !d.calisiyor {
            let neden = if d.hata.is_empty() { "Klip kaydı şu an çalışmıyor (oyun açıkken çalışır).".to_string() } else { d.hata.clone() };
            return Err(neden);
        }
        (d.k_us, d.klasor.clone(), d.sure)
    };
    let ffmpeg = ffmpeg_yolu().ok_or("FFmpeg bulunamadı.")?;
    let t = (istek_us - k_us) as f64 / 1e6;
    // Tuşa basılan anı içeren parça bitsin (en fazla ~3 sn)
    let bas = Instant::now();
    let mut parcalar = liste_oku(&klasor);
    while !parcalar.iter().any(|p| p.bit >= t) && bas.elapsed() < Duration::from_millis(3500) {
        tokio::time::sleep(Duration::from_millis(150)).await;
        parcalar = liste_oku(&klasor);
    }
    let secilen: Vec<&Parca> = parcalar.iter().filter(|p| p.bit > t - sure as f64 && p.bas < t).collect();
    let (Some(ilk), Some(son)) = (secilen.first(), secilen.last()) else {
        return Err("Henüz kaydedilmiş görüntü yok, birkaç saniye sonra tekrar dene.".into());
    };
    let s0 = ilk.bas;
    let s1 = t.min(son.bit);
    let uzunluk = s1 - s0;
    if uzunluk < 0.5 {
        return Err("Henüz kaydedilmiş görüntü yok, birkaç saniye sonra tekrar dene.".into());
    }
    // Parçaları hemen kopyala (FFmpeg üstüne yazmaya devam ediyor)
    let gecici = ana_klasor().join("klip-gecici").join(uuid::Uuid::new_v4().simple().to_string());
    std::fs::create_dir_all(&gecici).h()?;
    let temizle = TemizlikKlasoru(gecici.clone());
    let mut liste = String::new();
    for (i, p) in secilen.iter().enumerate() {
        let hedef = gecici.join(format!("{i:03}.ts"));
        std::fs::copy(klasor.join(&p.dosya), &hedef).map_err(|e| format!("Parça kopyalanamadı: {e}"))?;
        liste.push_str(&format!("file '{}'\n", hedef.display().to_string().replace('\\', "/").replace('\'', "'\\''")));
    }
    std::fs::write(gecici.join("liste.txt"), liste).h()?;
    // Ses (aynı aralık)
    #[cfg(windows)]
    let ses_var = {
        let d = DURUM.lock().unwrap();
        match &d.ses {
            Some(s) if !s.kaynak().is_empty() => {
                let wav = s.wav(k_us + (s0 * 1e6) as i64, k_us + (s1 * 1e6) as i64);
                drop(d);
                std::fs::write(gecici.join("ses.wav"), wav).is_ok()
            }
            _ => false,
        }
    };
    #[cfg(not(windows))]
    let ses_var = false;

    let ad = format!("KCZ klip {}.mp4", chrono::Local::now().format("%Y-%m-%d %H.%M.%S"));
    let cikti = klip_klasoru().join(&ad);
    let mut arg: Vec<String> = ["-hide_banner", "-loglevel", "error", "-y", "-f", "concat", "-safe", "0", "-i"].iter().map(|s| s.to_string()).collect();
    arg.push(gecici.join("liste.txt").display().to_string());
    if ses_var {
        arg.push("-i".into());
        arg.push(gecici.join("ses.wav").display().to_string());
        arg.extend(["-map", "0:v:0", "-map", "1:a:0", "-c:a", "aac", "-b:a", "192k"].iter().map(|s| s.to_string()));
    } else {
        arg.extend(["-map", "0:v:0"].iter().map(|s| s.to_string()));
    }
    arg.extend(["-c:v", "copy", "-t"].iter().map(|s| s.to_string()));
    arg.push(format!("{uzunluk:.3}"));
    arg.extend(["-movflags", "+faststart"].iter().map(|s| s.to_string()));
    arg.push(cikti.display().to_string());
    calistir(&ffmpeg, &arg, 90).await?;
    // Galeri için küçük resim
    let _ = kucuk_resim(&ffmpeg, &cikti, uzunluk).await;
    drop(temizle);
    let boyut = std::fs::metadata(&cikti).map(|m| m.len()).unwrap_or(0);
    log(format!("Klip kaydedildi: {} ({uzunluk:.1} sn{})", cikti.display(), if ses_var { ", sesli" } else { ", sessiz" }));
    Ok(json!({ "ad": ad, "sure": uzunluk, "boyut": boyut, "sesli": ses_var }))
}

struct TemizlikKlasoru(PathBuf);
impl Drop for TemizlikKlasoru {
    fn drop(&mut self) {
        let _ = std::fs::remove_dir_all(&self.0);
    }
}

async fn calistir(ffmpeg: &Path, arg: &[String], zaman_asimi: u64) -> Sonuc<()> {
    let mut k = tokio::process::Command::new(ffmpeg);
    k.args(arg).stdin(std::process::Stdio::null()).stdout(std::process::Stdio::null()).stderr(std::process::Stdio::piped());
    #[cfg(windows)]
    k.creation_flags(PENCERESIZ);
    let cocuk = k.spawn().map_err(|e| format!("FFmpeg başlatılamadı: {e}"))?;
    let sonuc = tokio::time::timeout(Duration::from_secs(zaman_asimi), cocuk.wait_with_output())
        .await
        .map_err(|_| "FFmpeg çok uzun sürdü.".to_string())?
        .h()?;
    if sonuc.status.success() {
        Ok(())
    } else {
        let h = String::from_utf8_lossy(&sonuc.stderr);
        Err(format!("FFmpeg hatası: {}", h.lines().rev().find(|l| !l.trim().is_empty()).unwrap_or("bilinmiyor")))
    }
}

async fn kucuk_resim(ffmpeg: &Path, klip: &Path, sure: f64) -> Sonuc<PathBuf> {
    let ad = klip.file_name().map(|a| a.to_string_lossy().to_string()).unwrap_or_default();
    let k = resim_klasoru();
    std::fs::create_dir_all(&k).h()?;
    let hedef = k.join(format!("{ad}.jpg"));
    let arg: Vec<String> = vec![
        "-hide_banner".into(),
        "-loglevel".into(),
        "error".into(),
        "-y".into(),
        "-ss".into(),
        format!("{:.2}", (sure * 0.4).max(0.0)),
        "-i".into(),
        klip.display().to_string(),
        "-frames:v".into(),
        "1".into(),
        "-vf".into(),
        "scale=480:-2".into(),
        "-q:v".into(),
        "4".into(),
        hedef.display().to_string(),
    ];
    calistir(ffmpeg, &arg, 30).await?;
    Ok(hedef)
}

/* ---------- KCZ Editör ---------- */
/// KCZ Editör'ün yeri ve şu an açık olup olmadığı.
/// Editör açılışta %LOCALAPPDATA%\KCZ\editor-son.json'a kendi yerini ve 2 sn'de bir zamanı yazar;
/// KCZ Editör Launcher ile kurulduysa %LOCALAPPDATA%\KCZ\editor.json'da da yeri var.
fn editor_bul() -> Option<(PathBuf, bool)> {
    let kok = PathBuf::from(std::env::var("LOCALAPPDATA").ok()?).join("KCZ");
    let oku = |ad: &str| -> Option<Value> { serde_json::from_str(&std::fs::read_to_string(kok.join(ad)).ok()?).ok() };
    let simdi = chrono::Utc::now().timestamp_millis();
    if let Some(v) = oku("editor-son.json") {
        let exe = PathBuf::from(metin(&v, "exe"));
        if exe.is_file() {
            let acik = v["zaman"].as_i64().is_some_and(|z| (simdi - z).abs() < 6000);
            return Some((exe, acik));
        }
    }
    let v = oku("editor.json")?;
    let exe = PathBuf::from(metin(&v, "exe"));
    exe.is_file().then_some((exe, false))
}

/// Klip adından güvenli yol (sadece klip klasöründeki .mp4)
fn klip_yolu(ad: &str) -> Sonuc<PathBuf> {
    if ad.is_empty() || ad.contains('/') || ad.contains('\\') || ad.contains("..") || !ad.to_lowercase().ends_with(".mp4") {
        return Err("Geçersiz dosya adı.".into());
    }
    let y = klip_klasoru().join(ad);
    if y.is_file() {
        Ok(y)
    } else {
        Err("Klip bulunamadı.".into())
    }
}

/// mp4'ün süresi (moov > mvhd); okunamazsa 0
fn mp4_suresi(yol: &Path) -> f64 {
    use std::io::{Read, Seek, SeekFrom};
    fn kutu(f: &mut std::fs::File, bas: u64, bit: u64, ad: &[u8; 4]) -> Option<(u64, u64)> {
        let mut konum = bas;
        while konum + 8 <= bit {
            f.seek(SeekFrom::Start(konum)).ok()?;
            let mut b = [0u8; 8];
            f.read_exact(&mut b).ok()?;
            let mut boyut = u32::from_be_bytes([b[0], b[1], b[2], b[3]]) as u64;
            let mut baslik = 8;
            if boyut == 1 {
                let mut g = [0u8; 8];
                f.read_exact(&mut g).ok()?;
                boyut = u64::from_be_bytes(g);
                baslik = 16;
            } else if boyut == 0 {
                boyut = bit - konum;
            }
            if boyut < baslik {
                return None;
            }
            if &b[4..8] == ad {
                return Some((konum + baslik, konum + boyut));
            }
            konum += boyut;
        }
        None
    }
    let Ok(mut f) = std::fs::File::open(yol) else { return 0.0 };
    let Ok(uzunluk) = f.metadata().map(|m| m.len()) else { return 0.0 };
    let Some((mb, me)) = kutu(&mut f, 0, uzunluk, b"moov") else { return 0.0 };
    let Some((vb, _)) = kutu(&mut f, mb, me, b"mvhd") else { return 0.0 };
    let mut b = [0u8; 32];
    if f.seek(SeekFrom::Start(vb)).is_err() || f.read_exact(&mut b).is_err() {
        return 0.0;
    }
    let (olcek, sure) = if b[0] == 1 {
        (u32::from_be_bytes([b[20], b[21], b[22], b[23]]) as f64, u64::from_be_bytes(b[24..32].try_into().unwrap()) as f64)
    } else {
        (u32::from_be_bytes([b[12], b[13], b[14], b[15]]) as f64, u32::from_be_bytes([b[16], b[17], b[18], b[19]]) as f64)
    };
    if olcek > 0.0 {
        sure / olcek
    } else {
        0.0
    }
}

fn durum_json() -> Value {
    let d = DURUM.lock().unwrap();
    #[cfg(windows)]
    let ses = d.ses.as_ref().map(|s| s.kaynak()).unwrap_or("");
    #[cfg(not(windows))]
    let ses = "";
    json!({
        "destek": cfg!(windows),
        "calisiyor": d.calisiyor,
        "kodlayici": d.kodlayici,
        "ses": ses,
        "hata": d.hata,
        "ffmpeg": ffmpeg_yolu().is_some(),
        "editor": editor_bul().is_some(),
        "klasor": klip_klasoru().display().to_string(),
    })
}

/* ---------- Arayüz komutları ---------- */
// Durum ve liste FFmpeg'i deneyip dosya okuduğu için arayüzü bekletmesin diye ayrı iş parçacığında
#[tauri::command]
pub async fn klip_durum() -> Value {
    tauri::async_runtime::spawn_blocking(durum_json).await.unwrap_or(Value::Null)
}

/// Klip kaydı açılınca: FFmpeg yoksa indir
#[tauri::command]
pub async fn klip_hazirla() -> Value {
    static INDIRILIYOR: AtomicBool = AtomicBool::new(false);
    if INDIRILIYOR.swap(true, Ordering::SeqCst) {
        return sonuc_json::<String>(Err("FFmpeg zaten indiriliyor, biraz bekle.".into()));
    }
    let s = ffmpeg_hazirla().await;
    INDIRILIYOR.store(false, Ordering::SeqCst);
    if s.is_ok() {
        uygula();
    }
    sonuc_json(s.map(|y| y.display().to_string()))
}

#[tauri::command]
pub async fn klip_kaydet() -> Value {
    sonuc_json(kaydet().await)
}

#[tauri::command]
pub async fn klipler() -> Value {
    tauri::async_runtime::spawn_blocking(klip_listesi).await.unwrap_or_else(|_| json!([]))
}

fn klip_listesi() -> Value {
    let mut liste: Vec<(u64, String, u64, PathBuf)> = vec![];
    if let Ok(o) = std::fs::read_dir(klip_klasoru()) {
        for g in o.flatten() {
            let ad = g.file_name().to_string_lossy().to_string();
            if !ad.to_lowercase().ends_with(".mp4") {
                continue;
            }
            let Ok(m) = g.metadata() else { continue };
            let z = m.modified().ok().and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok()).map(|d| d.as_millis() as u64).unwrap_or(0);
            liste.push((z, ad, m.len(), g.path()));
        }
    }
    liste.sort_by(|a, b| b.0.cmp(&a.0));
    json!(liste
        .into_iter()
        .take(200)
        .map(|(z, ad, boyut, yol)| json!({ "ad": ad, "zaman": z, "boyut": boyut, "sure": mp4_suresi(&yol) }))
        .collect::<Vec<_>>())
}

/// Klibin küçük resmi (yoksa üretilir)
#[tauri::command]
pub async fn klip_resim(ad: String) -> Result<tauri::ipc::Response, String> {
    let yol = klip_yolu(&ad)?;
    let resim = resim_klasoru().join(format!("{ad}.jpg"));
    if !resim.is_file() {
        let ffmpeg = ffmpeg_yolu().ok_or("FFmpeg yok")?;
        kucuk_resim(&ffmpeg, &yol, mp4_suresi(&yol)).await?;
    }
    let veri = std::fs::read(resim).map_err(|_| "Resim okunamadı.".to_string())?;
    Ok(tauri::ipc::Response::new(veri))
}

#[tauri::command]
pub fn klip_sil(ad: String) -> Value {
    let s = klip_yolu(&ad).and_then(|y| std::fs::remove_file(y).h()).map(|_| {
        let _ = std::fs::remove_file(resim_klasoru().join(format!("{ad}.jpg")));
        true
    });
    sonuc_json(s)
}

/// Klibi bilgisayarın video oynatıcısında aç
#[tauri::command]
pub fn klip_oynat(app: tauri::AppHandle, ad: String) -> Value {
    use tauri_plugin_opener::OpenerExt;
    sonuc_json(klip_yolu(&ad).and_then(|y| app.opener().open_path(y.display().to_string(), None::<&str>).h()).map(|_| true))
}

#[tauri::command]
pub fn klip_klasor(app: tauri::AppHandle, ad: Option<String>) -> bool {
    use tauri_plugin_opener::OpenerExt;
    if let Some(y) = ad.and_then(|a| klip_yolu(&a).ok()) {
        return app.opener().reveal_item_in_dir(y).is_ok();
    }
    app.opener().open_path(klip_klasoru().display().to_string(), None::<&str>).is_ok()
}

/// KCZ Editör'e istek: editör açıksa editor-ac.json'a `veri` yazılır (editör 1 sn'de bir bakar),
/// kapalıysa `arg` ile başlatılır.
fn editore_gonder(veri: Value, arg: std::ffi::OsString) -> Sonuc<bool> {
    let (exe, acik) = editor_bul().ok_or("KCZ Editör bu bilgisayarda bulunamadı.")?;
    if acik {
        let kok = PathBuf::from(std::env::var("LOCALAPPDATA").h()?).join("KCZ");
        // Windows, öndeki program izin vermezse başka pencerenin öne gelmesini engeller
        #[cfg(windows)]
        if let Some(pid) = std::fs::read_to_string(kok.join("editor-son.json"))
            .ok()
            .and_then(|m| serde_json::from_str::<Value>(&m).ok())
            .and_then(|v| v["pid"].as_u64())
        {
            unsafe {
                let _ = windows::Win32::UI::WindowsAndMessaging::AllowSetForegroundWindow(pid as u32);
            }
        }
        let gecici = kok.join("editor-ac.json.tmp");
        std::fs::write(&gecici, veri.to_string()).h()?;
        std::fs::rename(&gecici, kok.join("editor-ac.json")).h()?;
    } else {
        let mut k = std::process::Command::new(&exe);
        k.arg(arg);
        if let Some(d) = exe.parent() {
            k.current_dir(d);
        }
        k.spawn().map_err(|e| format!("KCZ Editör açılamadı: {e}"))?;
    }
    Ok(true)
}

/// Klibi KCZ Editör'de aç: editör açıksa yeni sekmede, kapalıysa klip ile başlatılır
#[tauri::command]
pub fn klip_editorde_ac(ad: String) -> Value {
    let s = klip_yolu(&ad).and_then(|yol| {
        let veri = json!({ "dosyalar": [yol.display().to_string()], "zaman": chrono::Utc::now().timestamp_millis() });
        editore_gonder(veri, yol.into_os_string())
    });
    sonuc_json(s)
}

/// "KCZ-7F3K-92QD", "7f3k 92qd" gibi yazımları tek biçime getirir; geçersizse None.
fn proje_kodu(girdi: &str) -> Option<String> {
    let mut s: String = girdi.chars().filter(|c| c.is_ascii_alphanumeric()).map(|c| c.to_ascii_uppercase()).collect();
    if s.len() == 11 && s.starts_with("KCZ") {
        s.drain(..3);
    }
    (s.len() == 8).then(|| format!("KCZ-{}-{}", &s[..4], &s[4..]))
}

/// Arkadaşın gönderdiği proje kodunu KCZ Editör'de açar (editör indirip projeyi açar)
#[tauri::command]
pub fn editor_kod_ac(kod: String) -> Value {
    let s = proje_kodu(&kod).ok_or_else(|| "Kod KCZ-XXXX-XXXX biçiminde olmalı.".to_string()).and_then(|k| {
        let veri = json!({ "kod": k, "zaman": chrono::Utc::now().timestamp_millis() });
        editore_gonder(veri, format!("--kod={k}").into())
    });
    sonuc_json(s)
}

#[cfg(test)]
mod proje_kodu_testi {
    use super::proje_kodu;

    #[test]
    fn yazimlar() {
        assert_eq!(proje_kodu("kcz 7f3k 92qd").as_deref(), Some("KCZ-7F3K-92QD"));
        assert_eq!(proje_kodu("7F3K92QD").as_deref(), Some("KCZ-7F3K-92QD"));
        assert_eq!(proje_kodu(" KCZ-7F3K-92QD ").as_deref(), Some("KCZ-7F3K-92QD"));
        assert_eq!(proje_kodu("KCZ-7F3K"), None);
        assert_eq!(proje_kodu(""), None);
    }
}
