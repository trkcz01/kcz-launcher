// Klip kaydı / geçmiş kaydı (Windows): oyun açıkken oyunun olduğu monitör, ekran kartının kodlayıcısıyla
// (NVIDIA NVENC / AMD AMF; yoksa Windows'un kodlayıcısı ya da işlemci) 2 sn'lik parçalar halinde diske
// yazılır, en eskisinin üstüne yazılarak hep son ~N sn tutulur. Oyunda F8 (KCZ Client) ya da launcher'daki
// düğme son N sn'yi tek mp4 yapar; oyunun sesi (arkadaşların sesli sohbetiyle) ve mikrofon (klip_ses.rs)
// ayarlanan seviyelerde karıştırılır. Klipler: Videolar\KCZ Klipler.
// Ayarlar (kalite, FPS, boyut, ses) launcher'dan ya da oyundaki Kayıt menüsünden (F9) gelir; oyuna durum
// köprü dosyasıyla gider (kopru_json). Kim açabilir: ayarlar::klip_seviye (Düşük'te kilitli).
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
/// FFmpeg indiriliyor (ve yüzdesi): oyundaki menü de gösterir
static INDIRILIYOR: AtomicBool = AtomicBool::new(false);
static INDIRME_YUZDE: AtomicU32 = AtomicU32::new(0);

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
    /// Kaydedilen görüntünün boyutu (ör. "1920×1080")
    boyut: String,
    /// Oyunun sesi (arkadaşlar açıksa launcher'ın sesli sohbetiyle birlikte)
    #[cfg(windows)]
    ses: Option<crate::klip_ses::SesKaydi>,
    #[cfg(windows)]
    mik: Option<crate::klip_ses::SesKaydi>,
    /// Ses kayıtları hangi ayarla kuruldu (değişince yeniden kurulur, görüntü kaydı sürer)
    ses_imza: String,
    mik_imza: String,
    hata: String,
}

static DURUM: LazyLock<Mutex<Durum>> = LazyLock::new(|| Mutex::new(Durum::default()));

/* ---------- Klasörler ---------- */
fn tampon_klasoru() -> PathBuf {
    ana_klasor().join("klip-tampon")
}

pub(crate) fn resim_klasoru() -> PathBuf {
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
    INDIRME_YUZDE.store(yuzde.min(100) as u32, Ordering::SeqCst);
    gonder("klip-ilerleme", json!({ "yuzde": yuzde, "metin": metin }));
}

/// FFmpeg'i indirir (aynı anda tek indirme). Hata metni ya da yol döner.
async fn ffmpeg_indir_tek() -> Sonuc<PathBuf> {
    if INDIRILIYOR.swap(true, Ordering::SeqCst) {
        return Err("FFmpeg zaten indiriliyor, biraz bekle.".into());
    }
    INDIRME_YUZDE.store(0, Ordering::SeqCst);
    let s = ffmpeg_hazirla().await;
    INDIRILIYOR.store(false, Ordering::SeqCst);
    if let Err(e) = &s {
        log(format!("Klip kaydı için FFmpeg indirilemedi: {e}"));
        DURUM.lock().unwrap().hata = format!("Kayıt aracı (FFmpeg) indirilemedi: {e}");
    }
    gonder("klip-durum", durum_json());
    s
}

/// Klip kaydı açık ama FFmpeg yoksa arka planda indir, bitince kaydı başlat
fn ffmpeg_gerekirse_indir() {
    if !cfg!(windows) || INDIRILIYOR.load(Ordering::SeqCst) || ffmpeg_yolu().is_some() {
        return;
    }
    tauri::async_runtime::spawn(async {
        if ffmpeg_indir_tek().await.is_ok() {
            uygula();
        }
    });
}

/// GPU'da küçültme (scale_d3d11, FFmpeg 8+) var mı
fn gpu_olcek_var(ffmpeg: &Path) -> bool {
    static BILINEN: LazyLock<Mutex<std::collections::HashMap<PathBuf, bool>>> = LazyLock::new(Default::default);
    if let Some(v) = BILINEN.lock().unwrap().get(ffmpeg) {
        return *v;
    }
    let mut k = std::process::Command::new(ffmpeg);
    k.args(["-hide_banner", "-h", "filter=scale_d3d11"]).stdin(std::process::Stdio::null());
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        k.creation_flags(PENCERESIZ);
    }
    let var = k
        .output()
        .map(|o| o.status.success() && String::from_utf8_lossy(&o.stdout).contains("Direct3D11"))
        .unwrap_or(false);
    BILINEN.lock().unwrap().insert(ffmpeg.to_path_buf(), var);
    var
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
    /// Bu kodlayıcının en fazla FPS'i (işlemcide 30)
    en_fps: u32,
    /// Ekran kartı belleğindeki (D3D11) kareyi doğrudan alır mı; almıyorsa önce indirilir
    gpu_girdi: bool,
}

const KODLAYICILAR: &[Kodlayici] = &[
    Kodlayici { ad: "NVIDIA NVENC", en_fps: 60, gpu_girdi: true },
    Kodlayici { ad: "AMD AMF", en_fps: 60, gpu_girdi: true },
    Kodlayici { ad: "Windows (Media Foundation)", en_fps: 60, gpu_girdi: false },
    Kodlayici { ad: "işlemci (x264)", en_fps: 30, gpu_girdi: false },
];

/// Kaydın görüntü ayarı (değişince FFmpeg yeniden başlar)
#[derive(Clone, PartialEq, Debug)]
struct VideoAyar {
    sure: u32,
    fps: u32,
    kalite: String,
    /// Yakalanan monitör: (DXGI çıkış sırası, genişlik, yükseklik); bilinmiyorsa 0. çıkış
    ekran: Option<(u32, u32, u32)>,
    /// Küçültülecekse hedef boyut
    olcek: Option<(u32, u32)>,
}

impl VideoAyar {
    fn simdiki() -> VideoAyar {
        let a = crate::ayarlar::getir();
        let ekran = oyun_ekrani(OYUN_PID.load(Ordering::SeqCst));
        let hedef_h = match a.klip_boyut.as_str() {
            "1080" => 1080,
            "720" => 720,
            _ => 0,
        };
        let olcek = ekran.and_then(|(_, w, h)| {
            (hedef_h > 0 && h > hedef_h && w > 0).then(|| {
                // Çift sayı olmalı (H.264)
                let yeni_w = ((w as u64 * hedef_h as u64 / h as u64) / 2 * 2) as u32;
                (yeni_w.max(2), hedef_h)
            })
        });
        VideoAyar { sure: a.klip_sure, fps: a.klip_fps, kalite: a.klip_kalite.clone(), ekran, olcek }
    }

    /// Kaydedilen boyut (bilinmiyorsa boş)
    fn boyut(&self) -> String {
        match (self.olcek, self.ekran) {
            (Some((w, h)), _) | (None, Some((_, w, h))) => format!("{w}×{h}"),
            _ => String::new(),
        }
    }
}

/// Kaliteye ve boyuta göre hedef bit hızı (kbit/sn). 1080p60'ta: Küçük 6, Normal 12, Yüksek 24 Mbit
/// (dakikada ~45 / 90 / 180 MB); başka boyut ve FPS'te piksel sayısına göre azalır/artar.
fn bit_hizi(kalite: &str, w: u32, h: u32, fps: u32) -> u32 {
    let taban = match kalite {
        "kucuk" => 6000.0,
        "yuksek" => 24000.0,
        _ => 12000.0,
    };
    let oran = (w.max(1) as f64 * h.max(1) as f64 * fps.max(1) as f64) / (1920.0 * 1080.0 * 60.0);
    (taban * oran.powf(0.75)).clamp(1500.0, 80000.0) as u32
}

fn kodlayici_argumanlari(i: usize, kalite: &str, kbps: u32) -> Vec<String> {
    let b = format!("{kbps}k");
    let tepe = format!("{}k", kbps * 3 / 2);
    let tampon = format!("{}k", kbps * 2);
    let crf = match kalite {
        "kucuk" => "28",
        "yuksek" => "20",
        _ => "23",
    };
    let v: Vec<&str> = match i {
        0 => vec![
            "-c:v", "h264_nvenc", "-preset", "p4", "-tune", "ll", "-rc", "vbr", "-b:v", &b, "-maxrate", &tepe, "-bufsize", &tampon, "-bf", "0",
            "-forced-idr", "1",
        ],
        1 => vec![
            "-c:v", "h264_amf", "-usage", "lowlatency", "-quality", "speed", "-rc", "vbr_peak", "-b:v", &b, "-maxrate", &tepe, "-bf", "0",
        ],
        2 => vec!["-c:v", "h264_mf", "-hw_encoding", "1", "-b:v", &b, "-pix_fmt", "nv12"],
        _ => vec![
            "-c:v", "libx264", "-preset", "ultrafast", "-tune", "zerolatency", "-crf", crf, "-maxrate", &tepe, "-bufsize", &tampon, "-pix_fmt",
            "yuv420p",
        ],
    };
    v.into_iter().map(String::from).collect()
}

fn parca_sayisi(sure: u32) -> u32 {
    sure / PARCA_SN + 8
}

fn ffmpeg_argumanlari(ffmpeg: &Path, i: usize, v: &VideoAyar, k_us: i64) -> Vec<String> {
    let kod = &KODLAYICILAR[i];
    let fps = v.fps.min(kod.en_fps);
    let cikis = v.ekran.map(|e| e.0).unwrap_or(0);
    // ddagrab ekran kartı belleğinde kare verir: küçültme mümkünse orada (scale_d3d11), değilse işlemcide
    let suzgec = match (v.olcek, gpu_olcek_var(ffmpeg), kod.gpu_girdi) {
        (Some((w, h)), true, true) => format!(",scale_d3d11=width={w}:height={h}:format=nv12"),
        (Some((w, h)), true, false) => format!(",scale_d3d11=width={w}:height={h}:format=nv12,hwdownload,format=nv12"),
        (Some((w, h)), false, true) => format!(",hwdownload,format=bgra,scale={w}:{h}:flags=bilinear,format=nv12"),
        (Some((w, h)), false, false) => format!(",hwdownload,format=bgra,scale={w}:{h}:flags=bilinear"),
        (None, _, true) => String::new(),
        (None, _, false) => ",hwdownload,format=bgra".into(),
    };
    let girdi = format!("ddagrab=output_idx={cikis}:framerate={fps}{suzgec},setpts=RTCTIME-{k_us}");
    let (w, h) = v.olcek.or(v.ekran.map(|e| (e.1, e.2))).unwrap_or((1920, 1080));
    let kbps = bit_hizi(&v.kalite, w, h, fps);
    let parca = parca_sayisi(v.sure).to_string();
    let mut a: Vec<String> = ["-hide_banner", "-nostats", "-loglevel", "error", "-copyts", "-f", "lavfi", "-i"]
        .iter()
        .map(|s| s.to_string())
        .collect();
    a.push(girdi);
    a.extend(kodlayici_argumanlari(i, &v.kalite, kbps));
    a.extend(
        [
            "-g".to_string(),
            (fps * PARCA_SN).to_string(),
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
fn ffmpeg_baslat(ffmpeg: &Path, i: usize, v: &VideoAyar, klasor: &Path) -> Result<(std::process::Child, i64), String> {
    use std::process::Stdio;
    let kod = &KODLAYICILAR[i];
    klasoru_temizle(klasor);
    let kayit = std::fs::File::create(klasor.join("ffmpeg.log")).h()?;
    let k_us = simdi_us();
    let mut k = std::process::Command::new(ffmpeg);
    k.args(ffmpeg_argumanlari(ffmpeg, i, v, k_us))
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
                    DURUM.lock().unwrap().hata = "Kayıt aracı (FFmpeg) indiriliyor…".into();
                    log("Klip kaydı başlamadı: FFmpeg bulunamadı, indiriliyor.");
                    ffmpeg_gerekirse_indir();
                    break;
                };
                let v = VideoAyar::simdiki();
                let sure = v.sure;
                // Önce daha önce çalışan kodlayıcı, yoksa sırayla hepsi
                let sira: Vec<usize> = match secili {
                    Some(i) => vec![i],
                    None => (0..KODLAYICILAR.len()).collect(),
                };
                let mut calisan = None;
                let mut hatalar = vec![];
                for i in sira {
                    match ffmpeg_baslat(&ffmpeg, i, &v, &klasor) {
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
                log(format!(
                    "Klip kaydı başladı ({}, {} {} FPS, {} kalite, monitör {}, son {sure} sn tutuluyor).",
                    KODLAYICILAR[i].ad,
                    v.boyut(),
                    v.fps.min(KODLAYICILAR[i].en_fps),
                    v.kalite,
                    v.ekran.map(|e| e.0 + 1).unwrap_or(1)
                ));
                {
                    let mut d = DURUM.lock().unwrap();
                    d.calisiyor = true;
                    d.k_us = k_us;
                    d.klasor = klasor.clone();
                    d.kodlayici = KODLAYICILAR[i].ad.to_string();
                    d.sure = sure;
                    d.boyut = v.boyut();
                    d.hata.clear();
                }
                sesleri_kur();
                gonder("klip-durum", durum_json());
                let mut cocuk = cocuk;
                let mut kapandi = false;
                let mut son_ekran = Instant::now();
                while ISTENEN.load(Ordering::SeqCst) {
                    std::thread::sleep(Duration::from_millis(500));
                    if let Ok(Some(_)) = cocuk.try_wait() {
                        kapandi = true;
                        break;
                    }
                    // Ses ayarı değiştiyse sadece ses kayıtları yeniden kurulur (geçmiş görüntü kaybolmaz)
                    sesleri_kur();
                    // Görüntü ayarı değiştiyse ya da oyun başka monitöre geçtiyse FFmpeg yeniden başlar
                    let y = crate::ayarlar::getir();
                    let ekran_bak = son_ekran.elapsed() > Duration::from_secs(3);
                    if y.klip_sure != v.sure || y.klip_fps != v.fps || y.klip_kalite != v.kalite || ekran_bak {
                        if ekran_bak {
                            son_ekran = Instant::now();
                        }
                        if VideoAyar::simdiki() != v {
                            log("Klip kaydı: ayar ya da monitör değişti, kayıt yeniden kuruluyor.");
                            break;
                        }
                    }
                }
                // Kaydetme sürerken parçalar silinmesin
                while KAYDEDILIYOR.load(Ordering::SeqCst) {
                    std::thread::sleep(Duration::from_millis(100));
                }
                {
                    let mut d = DURUM.lock().unwrap();
                    d.calisiyor = false;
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
                    d.mik = None;
                }
                d.ses_imza.clear();
                d.mik_imza.clear();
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

/* ---------- Ses kayıtları ---------- */
/// Oyun sesi ve mikrofon kayıtlarını ayara göre kurar; ayar aynıysa dokunmaz.
/// Arkadaşların sesi: KCZ sesli sohbeti launcher'ın içinde (WebView) çalıyor ve oyun da launcher'ın alt
/// süreci; launcher'ın süreç ağacının sesi alınınca oyun + arkadaşlar birlikte gelir.
fn sesleri_kur() {
    #[cfg(windows)]
    {
        let a = crate::ayarlar::getir();
        let oyun_pid = OYUN_PID.load(Ordering::SeqCst);
        // Sesli sohbet kapalıysa launcher'ın ağacında oyundan başka ses yok: yine doğru
        let hedef_pid = if a.klip_arkadas { std::process::id() } else { oyun_pid };
        let ses_imza = if a.klip_ses { format!("pid:{hedef_pid}") } else { "-".into() };
        let mik_imza = if a.klip_mik { format!("mik:{}", a.klip_mik_cihaz) } else { "-".into() };
        let mut d = DURUM.lock().unwrap();
        // Sadece değişen kurulur (değişmeyenin birikmiş sesi kaybolmasın)
        if d.ses_imza != ses_imza {
            d.ses = a.klip_ses.then(|| crate::klip_ses::SesKaydi::baslat((hedef_pid != 0).then_some(hedef_pid)));
            d.ses_imza = ses_imza;
        }
        if d.mik_imza != mik_imza {
            d.mik = a.klip_mik.then(|| crate::klip_ses::SesKaydi::mikrofon(&a.klip_mik_cihaz));
            d.mik_imza = mik_imza;
        }
    }
}

/* ---------- Oyunun monitörü ---------- */
/// Oyun penceresinin olduğu monitör: (ddagrab çıkış sırası, genişlik, yükseklik).
/// Pencere yoksa ya da simge durumundaysa son bilinen monitör (yoksa ilk monitör).
#[cfg(windows)]
fn oyun_ekrani(pid: u32) -> Option<(u32, u32, u32)> {
    use windows::Win32::Graphics::Dxgi::{CreateDXGIFactory1, IDXGIFactory1};
    use windows::Win32::Graphics::Gdi::{MonitorFromWindow, MONITOR_DEFAULTTONEAREST};
    use windows::Win32::UI::WindowsAndMessaging::IsIconic;
    static SON: LazyLock<Mutex<Option<(u32, u32, u32)>>> = LazyLock::new(|| Mutex::new(None));
    let pencere = (pid != 0).then(|| oyun_penceresi(pid)).flatten().filter(|h| unsafe { !IsIconic(*h).as_bool() });
    let son = *SON.lock().unwrap();
    if pencere.is_none() && son.is_some() {
        return son;
    }
    let monitor = pencere.map(|h| unsafe { MonitorFromWindow(h, MONITOR_DEFAULTTONEAREST) });
    // ddagrab varsayılan ekran kartının çıkışlarını sırayla sayar (output_idx)
    let bulunan = unsafe {
        let fabrika: IDXGIFactory1 = CreateDXGIFactory1().ok()?;
        let kart = fabrika.EnumAdapters1(0).ok()?;
        let mut ilk = None;
        let mut sonuc = None;
        let mut i = 0u32;
        while let Ok(cikis) = kart.EnumOutputs(i) {
            if let Ok(t) = cikis.GetDesc() {
                let r = t.DesktopCoordinates;
                let e = (i, (r.right - r.left).max(0) as u32, (r.bottom - r.top).max(0) as u32);
                if ilk.is_none() {
                    ilk = Some(e);
                }
                if monitor.is_some_and(|m| m == t.Monitor) {
                    sonuc = Some(e);
                    break;
                }
            }
            i += 1;
        }
        sonuc.or(ilk)
    };
    if pencere.is_some() && bulunan.is_some() {
        *SON.lock().unwrap() = bulunan;
    }
    bulunan.or(son)
}

#[cfg(not(windows))]
fn oyun_ekrani(_pid: u32) -> Option<(u32, u32, u32)> {
    None
}

/// Oyunun (java) görünen en büyük ana penceresi
#[cfg(windows)]
fn oyun_penceresi(pid: u32) -> Option<windows::Win32::Foundation::HWND> {
    use windows::core::BOOL;
    use windows::Win32::Foundation::{HWND, LPARAM, RECT};
    use windows::Win32::UI::WindowsAndMessaging::{EnumWindows, GetWindow, GetWindowRect, GetWindowThreadProcessId, IsWindowVisible, GW_OWNER};
    struct Ara {
        pid: u32,
        bulunan: Option<HWND>,
        alan: i64,
    }
    unsafe extern "system" fn bak(h: HWND, l: LPARAM) -> BOOL {
        let a = &mut *(l.0 as *mut Ara);
        let mut p = 0u32;
        GetWindowThreadProcessId(h, Some(&mut p));
        let sahipsiz = GetWindow(h, GW_OWNER).map(|o| o.is_invalid()).unwrap_or(true);
        if p == a.pid && IsWindowVisible(h).as_bool() && sahipsiz {
            let mut r = RECT::default();
            if GetWindowRect(h, &mut r).is_ok() {
                let alan = (r.right - r.left) as i64 * (r.bottom - r.top) as i64;
                if alan > a.alan {
                    a.alan = alan;
                    a.bulunan = Some(h);
                }
            }
        }
        BOOL::from(true)
    }
    let mut a = Ara { pid, bulunan: None, alan: 0 };
    unsafe {
        let _ = EnumWindows(Some(bak), LPARAM(&mut a as *mut Ara as isize));
    }
    a.bulunan
}

/* ---------- Oyun ve ayar olayları ---------- */
fn uygula() {
    let a = crate::ayarlar::getir();
    let istenen = cfg!(windows) && OYUN_ACIK.load(Ordering::SeqCst) && a.klip;
    ISTENEN.store(istenen, Ordering::SeqCst);
    if istenen {
        if ffmpeg_yolu().is_none() {
            // İlk kez: kayıt aracı indirilir, bitince kayıt kendiliğinden başlar
            ffmpeg_gerekirse_indir();
            return;
        }
        dongu();
    } else if a.klip && cfg!(windows) {
        // Oyun kapalıyken: açık geldiyse (Yüksek seviye) aracı şimdiden indir ki ilk oyunda hazır olsun
        ffmpeg_gerekirse_indir();
    }
}

/// Launcher açılışında: klip kaydı açıksa kayıt aracını hazırla (biraz bekleyip, açılışı yavaşlatmasın)
pub fn baslangic() {
    if !cfg!(windows) {
        return;
    }
    tauri::async_runtime::spawn(async {
        tokio::time::sleep(Duration::from_secs(40)).await;
        uygula();
    });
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
    let a = crate::ayarlar::getir();
    if !a.klip {
        if a.klip_seviye() == "dusuk" {
            bildir(dilde(
                "Geçmiş kaydı bu bilgisayarda kapalı (Düşük seviye).".into(),
                "Instant replay is off on this PC (Low level).".into(),
                "Keçmiş yazısı bu kompüterdə bağlıdır (Aşağı səviyyə).".into(),
                "Rückblick-Aufnahme ist auf diesem PC aus (Niedrige Stufe).".into(),
            ));
        } else {
            bildir(dilde(
                "Geçmiş kaydı kapalı. Kayıt menüsünden (F9) aç.".into(),
                "Instant replay is off. Turn it on in the Recording menu (F9).".into(),
                "Keçmiş yazısı bağlıdır. Yazı menyusundan (F9) aç.".into(),
                "Rückblick-Aufnahme ist aus. Im Aufnahme-Menü (F9) einschalten.".into(),
            ));
        }
        return;
    }
    match kaydet().await {
        Ok(v) => {
            let sn = v["sure"].as_f64().unwrap_or(0.0).round() as u64;
            bildir(dilde(
                format!("Klip kaydedildi ({sn} sn) ✓"),
                format!("Clip saved ({sn} s) ✓"),
                format!("Klip yazıldı ({sn} san) ✓"),
                format!("Clip gespeichert ({sn} s) ✓"),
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
    // Sesler (aynı aralık): oyun (+ arkadaşlar) ve mikrofon, ayardaki seviyelerle
    let ayar = crate::ayarlar::getir();
    let mut sesler: Vec<(PathBuf, f32)> = vec![];
    #[cfg(windows)]
    {
        let (bas, bit) = (k_us + (s0 * 1e6) as i64, k_us + (s1 * 1e6) as i64);
        let (oyun, mik) = {
            let d = DURUM.lock().unwrap();
            let al = |s: &Option<crate::klip_ses::SesKaydi>| s.as_ref().filter(|s| !s.kaynak().is_empty()).map(|s| s.wav(bas, bit));
            (al(&d.ses), al(&d.mik))
        };
        for (ad, wav, seviye) in [("oyun.wav", oyun, ayar.klip_oyun_ses), ("mik.wav", mik, ayar.klip_mik_ses)] {
            if let Some(w) = wav {
                let y = gecici.join(ad);
                if seviye > 0.0 && std::fs::write(&y, w).is_ok() {
                    sesler.push((y, seviye));
                }
            }
        }
    }
    let ses_var = !sesler.is_empty();

    let ad = format!("KCZ klip {}.mp4", chrono::Local::now().format("%Y-%m-%d %H.%M.%S"));
    let cikti = klip_klasoru().join(&ad);
    let mut arg: Vec<String> = ["-hide_banner", "-loglevel", "error", "-y", "-f", "concat", "-safe", "0", "-i"].iter().map(|s| s.to_string()).collect();
    arg.push(gecici.join("liste.txt").display().to_string());
    for (y, _) in &sesler {
        arg.push("-i".into());
        arg.push(y.display().to_string());
    }
    if ses_var {
        // [1:a]volume=…[s0];[2:a]volume=…[s1];[s0][s1]amix=…[ses]
        let mut suzgec: Vec<String> = sesler.iter().enumerate().map(|(i, (_, s))| format!("[{}:a]volume={s:.2}[s{i}]", i + 1)).collect();
        if sesler.len() > 1 {
            let girdiler: String = (0..sesler.len()).map(|i| format!("[s{i}]")).collect();
            suzgec.push(format!("{girdiler}amix=inputs={}:duration=longest:normalize=0[ses]", sesler.len()));
        } else {
            suzgec[0] = suzgec[0].replace("[s0]", "[ses]");
        }
        arg.extend(["-filter_complex".to_string(), suzgec.join(";")]);
        arg.extend(["-map", "0:v:0", "-map", "[ses]", "-c:a", "aac", "-b:a", "192k"].iter().map(|s| s.to_string()));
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
pub(crate) fn klip_yolu(ad: &str) -> Sonuc<PathBuf> {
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
pub(crate) fn mp4_suresi(yol: &Path) -> f64 {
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
    let (calisiyor, kodlayici, boyut, ses, mik, hata) = {
        let d = DURUM.lock().unwrap();
        #[cfg(windows)]
        let (ses, mik) = (d.ses.as_ref().map(|s| s.kaynak()).unwrap_or(""), d.mik.as_ref().map(|s| s.kaynak()).unwrap_or(""));
        #[cfg(not(windows))]
        let (ses, mik) = ("", "");
        (d.calisiyor, d.kodlayici.clone(), d.boyut.clone(), ses, mik, d.hata.clone())
    };
    json!({
        "destek": cfg!(windows),
        "seviye": crate::ayarlar::getir().klip_seviye(),
        "calisiyor": calisiyor,
        "kodlayici": kodlayici,
        "boyut": boyut,
        "ses": ses,
        "mik": mik,
        "hata": hata,
        "ffmpeg": ffmpeg_yolu().is_some(),
        "indiriliyor": INDIRILIYOR.load(Ordering::SeqCst),
        "yuzde": INDIRME_YUZDE.load(Ordering::SeqCst),
        "editor": editor_bul().is_some(),
        "klasor": klip_klasoru().display().to_string(),
    })
}

/* ---------- Oyundaki Kayıt menüsü (F9) ---------- */
/// Mikrofon listesi (30 sn'de bir arka planda yenilenir; köprüyü bekletmesin)
fn mikrofon_listesi() -> Vec<(String, String)> {
    static LISTE: LazyLock<Mutex<(Option<Instant>, Vec<(String, String)>)>> = LazyLock::new(|| Mutex::new((None, vec![])));
    static YENILENIYOR: AtomicBool = AtomicBool::new(false);
    let (zaman, l) = LISTE.lock().unwrap().clone();
    #[cfg(windows)]
    if zaman.is_none_or(|z| z.elapsed() > Duration::from_secs(30)) && !YENILENIYOR.swap(true, Ordering::SeqCst) {
        let _ = std::thread::Builder::new().name("klip-mikler".into()).spawn(|| {
            let yeni = crate::klip_ses::mikrofonlar();
            *LISTE.lock().unwrap() = (Some(Instant::now()), yeni);
            YENILENIYOR.store(false, Ordering::SeqCst);
        });
    }
    #[cfg(not(windows))]
    let _ = (zaman, &YENILENIYOR);
    l
}

/// En yeni n klip (ad, zaman, süre, boyut)
fn son_klipler(n: usize) -> Vec<Value> {
    let mut l: Vec<(u64, String, u64, PathBuf)> = vec![];
    if let Ok(o) = std::fs::read_dir(klip_klasoru()) {
        for g in o.flatten() {
            let ad = g.file_name().to_string_lossy().to_string();
            if !ad.to_lowercase().ends_with(".mp4") {
                continue;
            }
            let Ok(m) = g.metadata() else { continue };
            let z = m.modified().ok().and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok()).map(|d| d.as_millis() as u64).unwrap_or(0);
            l.push((z, ad, m.len(), g.path()));
        }
    }
    l.sort_by(|a, b| b.0.cmp(&a.0));
    l.into_iter()
        .take(n)
        .map(|(z, ad, boyut, yol)| json!({ "ad": ad, "zaman": z, "boyut": boyut, "sure": mp4_suresi(&yol) }))
        .collect()
}

/// Oyuna giden klip durumu ve ayarları (köprü dosyasında "klip")
pub fn kopru_json() -> Value {
    let a = crate::ayarlar::getir();
    let mut v = durum_json();
    v["acik"] = json!(a.klip);
    v["sure"] = json!(a.klip_sure);
    v["kalite"] = json!(a.klip_kalite);
    v["fps"] = json!(a.klip_fps);
    v["boyutAyar"] = json!(a.klip_boyut);
    v["oyunSes"] = json!(a.klip_ses);
    v["oyunSeviye"] = json!(a.klip_oyun_ses);
    v["mikAcik"] = json!(a.klip_mik);
    v["mikSeviye"] = json!(a.klip_mik_ses);
    v["mikCihaz"] = json!(a.klip_mik_cihaz);
    v["arkadas"] = json!(a.klip_arkadas);
    v["mikler"] = json!(mikrofon_listesi().into_iter().map(|(id, ad)| json!({ "id": id, "ad": ad })).collect::<Vec<_>>());
    v["son"] = json!(son_klipler(6));
    v
}

/// Oyundaki Kayıt menüsünden gelen ayar değişikliği (launcher ayarlarıyla aynı adlar)
pub fn oyundan_ayar(d: &Value) {
    const IZINLI: &[&str] = &[
        "klip", "klipSure", "klipKalite", "klipFps", "klipBoyut", "klipSes", "klipOyunSes", "klipMik", "klipMikSes", "klipMikCihaz", "klipArkadas",
    ];
    let mut yeni = json!({});
    for k in IZINLI {
        if let Some(x) = d.get(*k) {
            yeni[*k] = x.clone();
        }
    }
    if yeni.as_object().is_none_or(|o| o.is_empty()) {
        return;
    }
    if yeni.get("klip").is_some() {
        yeni["klipSecim"] = json!(true);
    }
    let a = crate::ayarlar::kaydet(&yeni);
    if yeni["klip"].as_bool() == Some(true) && !a.klip {
        bildir(dilde(
            "Geçmiş kaydı bu bilgisayarda kapalı (Düşük seviye).".into(),
            "Instant replay is off on this PC (Low level).".into(),
            "Keçmiş yazısı bu kompüterdə bağlıdır (Aşağı səviyyə).".into(),
            "Rückblick-Aufnahme ist auf diesem PC aus (Niedrige Stufe).".into(),
        ));
    }
    ayar_degisti();
    // Launcher'daki Ayarlar sayfası da güncellensin
    gonder("ayarlar-yenile", json!({}));
    gonder("klip-durum", durum_json());
}

/// Oyundan "Launcher'da düzenle": launcher'ı açıp klibi Galeri > Klipler'de göster
pub fn oyundan_goster(ad: &str) {
    crate::launcher_goster();
    gonder("klip-goster", json!({ "ad": ad }));
}

/// Oyundan "Klasörü aç": klibi Dosya Gezgini'nde seçili göster
pub fn oyundan_klasor(ad: &str) {
    #[cfg(windows)]
    {
        let mut k = std::process::Command::new("explorer.exe");
        match klip_yolu(ad) {
            Ok(y) => k.arg(format!("/select,{}", y.display())),
            Err(_) => k.arg(klip_klasoru()),
        };
        let _ = k.spawn();
    }
    #[cfg(not(windows))]
    let _ = ad;
}

#[tauri::command]
pub async fn klip_mikrofonlar() -> Value {
    #[cfg(windows)]
    {
        let l = tauri::async_runtime::spawn_blocking(crate::klip_ses::mikrofonlar).await.unwrap_or_default();
        json!(l.into_iter().map(|(id, ad)| json!({ "id": id, "ad": ad })).collect::<Vec<_>>())
    }
    #[cfg(not(windows))]
    json!([])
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
    if let Some(y) = ffmpeg_yolu() {
        return sonuc_json::<String>(Ok(y.display().to_string()));
    }
    let s = ffmpeg_indir_tek().await;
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
