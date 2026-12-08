// Galeri › Klipler › Düzenle: klibin bir bölümünü kes, Yatay / Dikey 9:16 (ortadan kırp ya da bulanık arka plan) /
// Kare yap, hedefe göre kodla (Orijinal kalite / Discord'a sığdır 10 MB / TikTok-Shorts 1080×1920) ve yeni dosya
// olarak klip klasörüne kaydet. Asıl klibe dokunulmaz. Discord'a gönder: dosya panoya (Explorer'da kopyalamış gibi)
// konur, Discord açılır, kullanıcı sohbete Ctrl+V yapar.
use crate::klip::{klip_klasoru, klip_yolu, mp4_suresi};
use crate::ortak::*;
use serde::Deserialize;
use serde_json::{json, Value};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};

static CALISIYOR: AtomicBool = AtomicBool::new(false);
static IPTAL: AtomicBool = AtomicBool::new(false);

/// Discord'un ücretsiz yükleme sınırı (10 MB); güvenli pay bırakılarak hedeflenir
const DISCORD_SINIR: u64 = 10 * 1024 * 1024;

#[derive(Deserialize, Debug, Clone)]
#[serde(rename_all = "camelCase", default)]
pub struct Duzen {
    pub ad: String,
    /// Kesilecek bölüm (sn)
    pub bas: f64,
    pub bit: f64,
    /// "yatay" | "dikey" | "dikey_bulanik" | "kare"
    pub bicim: String,
    /// Dikey/kare kırpmada yatay konum: 0 = sol, 0.5 = orta, 1 = sağ
    pub konum: f64,
    /// "orijinal" | "discord" | "tiktok"
    pub hedef: String,
    /// Sesi koru
    pub ses: bool,
}

impl Default for Duzen {
    fn default() -> Self {
        Duzen { ad: String::new(), bas: 0.0, bit: 0.0, bicim: "yatay".into(), konum: 0.5, hedef: "orijinal".into(), ses: true }
    }
}

/// Çıkış boyutu ve görüntü süzgeci (girdi [0:v], çıkış [v])
fn suzgec(bicim: &str, konum: f64, w: u32, h: u32) -> String {
    let k = konum.clamp(0.0, 1.0);
    match bicim {
        "dikey" => format!(
            "[0:v]crop=w='trunc(ih*9/16/2)*2':h=ih:x='(iw-trunc(ih*9/16/2)*2)*{k:.3}':y=0,scale={w}:{h}:flags=lanczos,setsar=1,format=yuv420p[v]"
        ),
        "dikey_bulanik" => {
            // Arka plan: aynı görüntü küçültülüp bulanıklaştırılır (hızlı), sonra büyütülür; önde tam görüntü
            let (kw, kh) = ((w / 4) / 2 * 2, (h / 4) / 2 * 2);
            format!(
                "[0:v]split=2[a][b];\
                 [a]scale={kw}:{kh}:force_original_aspect_ratio=increase,crop={kw}:{kh},boxblur=8:2,scale={w}:{h},eq=brightness=-0.07[arka];\
                 [b]scale={w}:-2:flags=lanczos[on];\
                 [arka][on]overlay=(W-w)/2:(H-h)/2,setsar=1,format=yuv420p[v]"
            )
        }
        "kare" => format!("[0:v]crop=w=ih:h=ih:x='(iw-ih)*{k:.3}':y=0,scale={w}:{h}:flags=lanczos,setsar=1,format=yuv420p[v]"),
        // Yatay: yükseklik h (0 = olduğu gibi)
        _ if h == 0 => "[0:v]setsar=1,format=yuv420p[v]".into(),
        _ => format!("[0:v]scale=-2:'min({h},ih)':flags=lanczos,setsar=1,format=yuv420p[v]"),
    }
}

/// Biçim + hedef → çıkış boyutu (yatayda sadece yükseklik; 0 = olduğu gibi) ve FPS sınırı
fn boyut(bicim: &str, hedef: &str, video_kbps: u32) -> (u32, u32, Option<u32>) {
    // Discord'da bit hızı azsa daha küçük boyut ve 30 FPS (görüntü bozulmasın)
    let (kisa, fps) = match hedef {
        "discord" if video_kbps >= 2500 => (720, None),
        "discord" if video_kbps >= 1400 => (720, Some(30)),
        "discord" if video_kbps >= 800 => (540, Some(30)),
        "discord" => (360, Some(30)),
        _ => (1080, None),
    };
    match bicim {
        "dikey" | "dikey_bulanik" => (kisa, kisa * 16 / 9, fps),
        "kare" => (kisa, kisa, fps),
        _ if hedef == "orijinal" => (0, 0, fps),
        _ => (0, kisa, fps),
    }
}

/// Kodlayıcı argümanları: sırayla NVENC, AMF, Windows (MF), işlemci (x264). `kbps` sabit hedef (Discord) ya da üst sınır.
fn kodlayici(i: usize, kbps: u32, sabit: bool) -> Vec<String> {
    let b = format!("{kbps}k");
    let tepe = format!("{}k", if sabit { kbps } else { kbps * 3 / 2 });
    let tampon = format!("{}k", kbps * 2);
    let v: Vec<&str> = match i {
        0 if sabit => vec!["-c:v", "h264_nvenc", "-preset", "p6", "-rc", "cbr", "-b:v", &b, "-maxrate", &tepe, "-bufsize", &tampon],
        0 => vec!["-c:v", "h264_nvenc", "-preset", "p6", "-rc", "vbr", "-cq", "21", "-b:v", &b, "-maxrate", &tepe, "-bufsize", &tampon],
        1 => vec!["-c:v", "h264_amf", "-quality", "quality", "-rc", if sabit { "cbr" } else { "vbr_peak" }, "-b:v", &b, "-maxrate", &tepe],
        2 => vec!["-c:v", "h264_mf", "-hw_encoding", "1", "-b:v", &b],
        _ if sabit => vec!["-c:v", "libx264", "-preset", "veryfast", "-b:v", &b, "-maxrate", &tepe, "-bufsize", &tampon],
        _ => vec!["-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-maxrate", &tepe, "-bufsize", &tampon],
    };
    v.into_iter().map(String::from).collect()
}

/// Yeni dosya adı: "<asıl ad>-<ek>.mp4", varsa -2, -3…
fn yeni_ad(ad: &str, ek: &str) -> String {
    let kok = ad.strip_suffix(".mp4").or_else(|| ad.strip_suffix(".MP4")).unwrap_or(ad);
    let k = klip_klasoru();
    for n in 1..1000 {
        let aday = if n == 1 { format!("{kok}-{ek}.mp4") } else { format!("{kok}-{ek}-{n}.mp4") };
        if !k.join(&aday).exists() {
            return aday;
        }
    }
    format!("{kok}-{ek}-{}.mp4", chrono::Utc::now().timestamp_millis())
}

fn ilerleme(yuzde: f64, asama: &str) {
    gonder("klip-duzen-ilerleme", json!({ "yuzde": yuzde.clamp(0.0, 100.0).round(), "asama": asama }));
}

/// FFmpeg'i çalıştır, ilerlemeyi (-progress) arayüze bildir; `taban`..`taban+pay` yüzde aralığında
async fn kodla(ffmpeg: &Path, arg: &[String], sure: f64, taban: f64, pay: f64, asama: &str) -> Sonuc<()> {
    use tokio::io::{AsyncBufReadExt, AsyncReadExt, BufReader};
    let mut k = tokio::process::Command::new(ffmpeg);
    k.args(arg).stdin(std::process::Stdio::null()).stdout(std::process::Stdio::piped()).stderr(std::process::Stdio::piped());
    #[cfg(windows)]
    k.creation_flags(PENCERESIZ);
    let mut cocuk = k.spawn().map_err(|e| format!("FFmpeg başlatılamadı: {e}"))?;
    let mut hata_cikti = cocuk.stderr.take();
    let hata_isi = tokio::spawn(async move {
        let mut s = String::new();
        if let Some(e) = hata_cikti.as_mut() {
            let _ = e.read_to_string(&mut s).await;
        }
        s
    });
    if let Some(o) = cocuk.stdout.take() {
        let mut satirlar = BufReader::new(o).lines();
        loop {
            if IPTAL.load(Ordering::SeqCst) {
                let _ = cocuk.start_kill();
                break;
            }
            match tokio::time::timeout(std::time::Duration::from_millis(700), satirlar.next_line()).await {
                Ok(Ok(Some(s))) => {
                    // out_time_us (eski sürümlerde out_time_ms de µs'dir)
                    if let Some(us) = s.strip_prefix("out_time_us=").or_else(|| s.strip_prefix("out_time_ms=")) {
                        if let Ok(us) = us.trim().parse::<f64>() {
                            if sure > 0.0 {
                                ilerleme(taban + pay * (us / 1e6 / sure).clamp(0.0, 1.0), asama);
                            }
                        }
                    }
                }
                Ok(_) => break,
                Err(_) => continue,
            }
        }
    }
    let durum = cocuk.wait().await.h()?;
    let hata = hata_isi.await.unwrap_or_default();
    if IPTAL.load(Ordering::SeqCst) {
        return Err("İptal edildi.".into());
    }
    if durum.success() {
        Ok(())
    } else {
        Err(format!("FFmpeg hatası: {}", hata.lines().rev().find(|l| !l.trim().is_empty()).unwrap_or("bilinmiyor")))
    }
}

async fn duzenle(d: Duzen) -> Sonuc<Value> {
    let girdi = klip_yolu(&d.ad)?;
    let ffmpeg = crate::klip::ffmpeg_yolu().ok_or("Kayıt aracı (FFmpeg) yok. Ayarlar > Klip kaydı'ndan indir.")?;
    let tam = mp4_suresi(&girdi);
    let bas = d.bas.max(0.0);
    let mut bit = if d.bit > 0.0 { d.bit } else { tam };
    if tam > 0.0 {
        bit = bit.min(tam);
    }
    if bit - bas < 0.5 {
        return Err("Seçilen bölüm çok kısa (en az yarım saniye).".into());
    }
    let sure = bit - bas;
    // TikTok her zaman dikey: yatay/kare seçiliyse bulanık arka planlı dikey yapılır
    let bicim = match (d.hedef.as_str(), d.bicim.as_str()) {
        ("tiktok", "dikey") => "dikey",
        ("tiktok", _) => "dikey_bulanik",
        (_, b @ ("dikey" | "dikey_bulanik" | "kare")) => b,
        _ => "yatay",
    };
    let hedef = match d.hedef.as_str() {
        "discord" | "tiktok" => d.hedef.as_str(),
        _ => "orijinal",
    };
    let ses_kbps: u32 = if !d.ses { 0 } else if hedef == "discord" { 96 } else { 160 };
    // Discord: toplam ~9.3 MB (kap/başlık payı), sesten artanı görüntüye
    let discord_kbps = |carpan: f64| -> u32 {
        let toplam = 9.3 * 1024.0 * 1024.0 * 8.0 / 1000.0 / sure; // kbit/sn
        (((toplam - ses_kbps as f64) * 0.96 * carpan) as u32).max(120)
    };
    let ek = match (hedef, bicim) {
        ("discord", _) => "discord",
        ("tiktok", _) => "tiktok",
        (_, "dikey" | "dikey_bulanik") => "dikey",
        (_, "kare") => "kare",
        _ => "kesit",
    };
    let ad = yeni_ad(&d.ad, ek);
    let hedef_yol = klip_klasoru().join(&ad);
    // Bitene kadar galeride görünmesin diye .mp4 olmayan geçici adla yazılır
    let gecici = klip_klasoru().join(format!(".{ad}.yaziliyor"));

    let mut carpan = 1.0;
    let mut son_hata = String::new();
    for deneme in 0..3 {
        let kbps = match hedef {
            "discord" => discord_kbps(carpan),
            "tiktok" => 12000,
            _ => 16000,
        };
        let (w, h, fps) = boyut(bicim, hedef, kbps);
        let mut tamam = false;
        for i in 0..4 {
            let mut a: Vec<String> = ["-hide_banner", "-nostats", "-loglevel", "error", "-y", "-progress", "pipe:1"].iter().map(|s| s.to_string()).collect();
            a.extend(["-ss".into(), format!("{bas:.3}"), "-i".into(), girdi.display().to_string(), "-t".into(), format!("{sure:.3}")]);
            let mut sz = suzgec(bicim, d.konum, w, h);
            if let Some(f) = fps {
                sz = sz.replacen("[v]", &format!(",fps={f}[v]"), 1);
            }
            a.extend(["-filter_complex".into(), sz, "-map".into(), "[v]".into()]);
            if ses_kbps > 0 {
                a.extend(["-map".into(), "0:a:0?".into(), "-c:a".into(), "aac".into(), "-b:a".into(), format!("{ses_kbps}k"), "-ac".into(), "2".into()]);
            } else {
                a.push("-an".into());
            }
            a.extend(kodlayici(i, kbps, hedef == "discord"));
            a.extend(["-movflags".into(), "+faststart".into(), "-f".into(), "mp4".into(), gecici.display().to_string()]);
            let asama = if deneme == 0 { "Kodlanıyor" } else { "Discord'a sığdırılıyor" };
            match kodla(&ffmpeg, &a, sure, if deneme == 0 { 0.0 } else { 50.0 }, if deneme == 0 { 100.0 } else { 50.0 }, asama).await {
                Ok(()) => {
                    log(format!("Klip düzenlendi: {ad} ({bicim}, {hedef}, {kbps} kbit/sn, kodlayıcı {i})"));
                    tamam = true;
                    break;
                }
                Err(e) => {
                    let _ = std::fs::remove_file(&gecici);
                    if IPTAL.load(Ordering::SeqCst) {
                        return Err(e);
                    }
                    log(format!("Klip düzenleme: kodlayıcı {i} olmadı: {e}"));
                    son_hata = e;
                }
            }
        }
        if !tamam {
            return Err(if son_hata.is_empty() { "Klip düzenlenemedi.".into() } else { son_hata });
        }
        let boyut_b = std::fs::metadata(&gecici).map(|m| m.len()).unwrap_or(0);
        if hedef == "discord" && boyut_b > DISCORD_SINIR && deneme < 2 {
            // Sığmadı: aradaki farka göre bit hızını düşürüp yeniden
            carpan *= (DISCORD_SINIR as f64 / boyut_b as f64) * 0.92;
            let _ = std::fs::remove_file(&gecici);
            continue;
        }
        std::fs::rename(&gecici, &hedef_yol).map_err(|e| format!("Dosya kaydedilemedi: {e}"))?;
        ilerleme(100.0, "Bitti");
        return Ok(json!({
            "ad": ad,
            "boyut": boyut_b,
            "sure": sure,
            "sigdi": hedef != "discord" || boyut_b <= DISCORD_SINIR,
        }));
    }
    Err("Klip Discord'a sığdırılamadı; daha kısa bir bölüm seç.".into())
}

/// Klibi düzenleyip yeni dosya olarak kaydet (aynı anda tek iş)
#[tauri::command]
pub async fn klip_duzenle(duzen: Duzen) -> Value {
    if CALISIYOR.swap(true, Ordering::SeqCst) {
        return json!({ "ok": false, "hata": "Başka bir klip düzenleniyor, bitmesini bekle." });
    }
    IPTAL.store(false, Ordering::SeqCst);
    let s = duzenle(duzen).await;
    CALISIYOR.store(false, Ordering::SeqCst);
    sonuc_json(s)
}

#[tauri::command]
pub fn klip_duzen_iptal() {
    if CALISIYOR.load(Ordering::SeqCst) {
        IPTAL.store(true, Ordering::SeqCst);
    }
}

/// Klibin tam yolu (önizleme oynatıcısı için; asset protokolüyle sadece klip klasörü açık)
#[tauri::command]
pub fn klip_yol(ad: String) -> Value {
    sonuc_json(klip_yolu(&ad).map(|y| y.display().to_string()))
}

/// Discord'a gönder: dosyayı panoya koy (Ctrl+V ile yapıştırılır)
#[tauri::command]
pub fn klip_panoya(ad: String) -> Value {
    sonuc_json(klip_yolu(&ad).and_then(|y| panoya_dosya(&y)).map(|_| true))
}

#[cfg(windows)]
fn panoya_dosya(yol: &Path) -> Sonuc<()> {
    use std::os::windows::ffi::OsStrExt;
    use windows::Win32::Foundation::{GlobalFree, HANDLE};
    use windows::Win32::System::DataExchange::{CloseClipboard, EmptyClipboard, OpenClipboard, SetClipboardData};
    use windows::Win32::System::Memory::{GlobalAlloc, GlobalLock, GlobalUnlock, GMEM_MOVEABLE, GMEM_ZEROINIT};
    use windows::Win32::UI::Shell::DROPFILES;
    const CF_HDROP: u32 = 15;
    let tam: PathBuf = std::fs::canonicalize(yol).unwrap_or_else(|_| yol.to_path_buf());
    // canonicalize \\?\ ekler; Explorer biçimi düz yol ister
    let duz = tam.display().to_string();
    let duz = duz.strip_prefix(r"\\?\").unwrap_or(&duz).to_string();
    let genis: Vec<u16> = std::ffi::OsStr::new(&duz).encode_wide().chain([0u16, 0u16]).collect();
    let bas = std::mem::size_of::<DROPFILES>();
    let boyut = bas + genis.len() * 2;
    unsafe {
        let h = GlobalAlloc(GMEM_MOVEABLE | GMEM_ZEROINIT, boyut).map_err(|e| format!("Pano belleği ayrılamadı: {e}"))?;
        let p = GlobalLock(h) as *mut u8;
        if p.is_null() {
            let _ = GlobalFree(Some(h));
            return Err("Pano belleği kilitlenemedi.".into());
        }
        let df = p as *mut DROPFILES;
        (*df).pFiles = bas as u32;
        (*df).fWide = true.into();
        std::ptr::copy_nonoverlapping(genis.as_ptr() as *const u8, p.add(bas), genis.len() * 2);
        let _ = GlobalUnlock(h);
        // Pano başka uygulamada açık olabilir: birkaç kez dene
        let mut acik = false;
        for _ in 0..15 {
            if OpenClipboard(None).is_ok() {
                acik = true;
                break;
            }
            std::thread::sleep(std::time::Duration::from_millis(30));
        }
        if !acik {
            let _ = GlobalFree(Some(h));
            return Err("Pano şu an meşgul, tekrar dene.".into());
        }
        let _ = EmptyClipboard();
        let r = SetClipboardData(CF_HDROP, Some(HANDLE(h.0)));
        let _ = CloseClipboard();
        if r.is_err() {
            let _ = GlobalFree(Some(h));
            return Err("Dosya panoya konamadı.".into());
        }
    }
    Ok(())
}

#[cfg(not(windows))]
fn panoya_dosya(_yol: &Path) -> Sonuc<()> {
    Err("Dosyayı panoya koymak şimdilik sadece Windows'ta var. Klasörde göster ile dosyayı Discord'a sürükle.".into())
}

#[cfg(test)]
mod testler {
    use super::*;

    #[test]
    fn boyutlar() {
        assert_eq!(boyut("dikey", "tiktok", 12000), (1080, 1920, None));
        assert_eq!(boyut("kare", "orijinal", 16000), (1080, 1080, None));
        assert_eq!(boyut("yatay", "orijinal", 16000), (0, 0, None));
        assert_eq!(boyut("yatay", "discord", 3000), (0, 720, None));
        assert_eq!(boyut("dikey_bulanik", "discord", 900), (540, 960, Some(30)));
        assert_eq!(boyut("yatay", "discord", 500), (0, 360, Some(30)));
    }

    #[test]
    fn suzgecler() {
        assert_eq!(suzgec("yatay", 0.5, 0, 0), "[0:v]setsar=1,format=yuv420p[v]");
        assert!(suzgec("dikey", 0.25, 1080, 1920).contains("*0.250"));
    }
}
