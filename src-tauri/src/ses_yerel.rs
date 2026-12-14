//! KCZ yakınlık sesli sohbeti: Linux'ta yerel (Rust) uygulama.
//!
//! Linux'taki WebKitGTK, dağıtımların paketlerinde WebRTC'yi kapalı getirdiği için ses orada
//! arayüzde (ses.js) değil burada işlenir: mikrofon ve hoparlör cpal ile, sıkıştırma Opus ile,
//! bağlantı webrtc-rs ile. Eşleştirme mesajları ses.js ile birebir aynı biçimdedir, böylece
//! Linux'taki oyuncu Windows'takilerle konuşabilir.

use crate::ortak::*;
use crate::sunucu::{kimlik, kimlik_hatasi, rpc};
use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet, VecDeque};
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::{Arc, LazyLock, Mutex};
use std::time::{Duration, Instant};
use webrtc::api::interceptor_registry::register_default_interceptors;
use webrtc::api::media_engine::{MediaEngine, MIME_TYPE_OPUS};
use webrtc::api::APIBuilder;
use webrtc::ice_transport::ice_candidate::{RTCIceCandidate, RTCIceCandidateInit};
use webrtc::ice_transport::ice_server::RTCIceServer;
use webrtc::interceptor::registry::Registry;
use webrtc::media::Sample;
use webrtc::peer_connection::configuration::RTCConfiguration;
use webrtc::peer_connection::policy::ice_transport_policy::RTCIceTransportPolicy;
use webrtc::peer_connection::peer_connection_state::RTCPeerConnectionState;
use webrtc::peer_connection::sdp::session_description::RTCSessionDescription;
use webrtc::peer_connection::RTCPeerConnection;
use webrtc::rtp_transceiver::rtp_codec::RTCRtpCodecCapability;
use webrtc::track::track_local::track_local_static_sample::TrackLocalStaticSample;
use webrtc::track::track_local::TrackLocal;

const MESAFE: f32 = 48.0; // bu kadar blok uzaktaki duyulmaz
const BAGLAN: f64 = 40.0; // bu mesafeye girince bağlan
const KOP: f64 = 64.0; // bundan uzaklaşınca bağlantıyı kapat
const EN_FAZLA: usize = 8;
const ORAN: u32 = 48_000; // Opus/WebRTC örnekleme hızı
const CERCEVE: usize = 960; // 20 ms

/// Bir eşin çalınacak sesi (48 kHz mono) ve ses düzeyi
#[derive(Default)]
struct Calma {
    tampon: VecDeque<f32>,
    kazanc: f32,
    seviye: f32,
}

struct Es {
    pc: Arc<RTCPeerConnection>,
    ad: String,
    adaylar: Vec<RTCIceCandidateInit>,
}

#[derive(Default)]
struct Durum {
    oda: Option<String>,
    ben: String,
    odadakiler: HashMap<String, (String, bool)>, // uuid -> (ad, arkadaş mı)
    sadece_arkadas: bool,
    esler: HashMap<String, Es>,
    son_katil: Option<Instant>,
    son_sinyal: Option<Instant>,
    son_durum: Option<Instant>,
    hata: String,
    /// Odaya girildi ve liste alındı
    oda_tamam: bool,
    /// Aktarma sunucusu var mı (yoksa sadece arkadaşlarla)
    aktarma: bool,
}

static DURUM: LazyLock<tokio::sync::Mutex<Durum>> = LazyLock::new(Default::default);
static CALMA: LazyLock<Mutex<HashMap<String, Calma>>> = LazyLock::new(Default::default);
static MIKROFON: LazyLock<Mutex<VecDeque<f32>>> = LazyLock::new(Default::default);
static KONUS: AtomicBool = AtomicBool::new(false);
static SES_ACIK: AtomicBool = AtomicBool::new(false);
static IZ: LazyLock<Mutex<Option<Arc<TrackLocalStaticSample>>>> = LazyLock::new(Default::default);
static ISLENIYOR: AtomicBool = AtomicBool::new(false);
/// Her açılışta artar: eski ses iş parçacığı yenisi açılınca kendini kapatsın
static NESIL: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

/* ---------- Oyundaki ses ayarları (SesEkrani) ---------- */

/// Kendini dinle: mikrofon sesi bu adla çalma listesine girer
const DENEME: &str = "__deneme";

#[derive(Clone)]
struct SesAyar {
    sesle: bool, // true: sesle açılır, false: bas-konuş
    esik: f32,   // 0..1 (-60 dB .. 0 dB)
    mik_kazanc: f32,
    genel: f32,
    mik_kapali: bool,
    sagir: bool,
    kisi_ses: HashMap<String, f32>,
    sustur: HashSet<String>,
    giris: String, // cihaz adı ("" = varsayılan)
    cikis: String,
    deneme: bool,
    ekran: bool,
}

impl Default for SesAyar {
    fn default() -> Self {
        Self {
            sesle: false,
            esik: 0.45,
            mik_kazanc: 1.0,
            genel: 1.0,
            mik_kapali: false,
            sagir: false,
            kisi_ses: HashMap::new(),
            sustur: HashSet::new(),
            giris: String::new(),
            cikis: String::new(),
            deneme: false,
            ekran: false,
        }
    }
}

static AYAR: LazyLock<Mutex<SesAyar>> = LazyLock::new(Default::default);
/// Mikrofon seviyesi (f32 bitleri, 0..1), kapı açık mı, mikrofon açık mı, odada mı (ses gönderilsin mi)
static MIK_SEVIYE: AtomicU32 = AtomicU32::new(0);
static ACIK: AtomicBool = AtomicBool::new(false);
static MIK_VAR: AtomicBool = AtomicBool::new(false);
static ODADA: AtomicBool = AtomicBool::new(false);
/// Açık ses donanımının cihaz adları (değişince yeniden açılır)
static DONANIM: LazyLock<Mutex<(String, String)>> = LazyLock::new(Default::default);
/// Cihaz listesi (girişler, çıkışlar) ve son tarama
static CIHAZLAR: LazyLock<Mutex<(Vec<String>, Vec<String>, Option<Instant>)>> = LazyLock::new(Default::default);

fn sayi(v: &Value, k: &str, en: f32, cok: f32, yedek: f32) -> f32 {
    v[k].as_f64().map(|x| (x as f32).clamp(en, cok)).unwrap_or(yedek)
}

/// kcz-ses.json'daki ayarları al (her olayda; tur beklerken de)
fn ayar_al(v: &Value) {
    let mut a = SesAyar {
        sesle: v["mod"].as_str() == Some("ses"),
        esik: sayi(v, "esik", 0.05, 0.95, 0.45),
        mik_kazanc: sayi(v, "mikKazanc", 0.0, 2.0, 1.0),
        genel: sayi(v, "genelSes", 0.0, 2.0, 1.0),
        mik_kapali: v["mikKapali"].as_bool().unwrap_or(false),
        sagir: v["sagir"].as_bool().unwrap_or(false),
        giris: metin(v, "girisCihaz"),
        cikis: metin(v, "cikisCihaz"),
        deneme: v["deneme"].as_bool().unwrap_or(false),
        ekran: v["ekran"].as_bool().unwrap_or(false),
        ..Default::default()
    };
    if let Some(o) = v["kisiSes"].as_object() {
        for (k, x) in o {
            if let Some(f) = x.as_f64() {
                a.kisi_ses.insert(temiz(k), (f as f32).clamp(0.0, 2.0));
            }
        }
    }
    if let Some(l) = v["kisiSustur"].as_array() {
        for x in l {
            if let Some(s) = x.as_str() {
                a.sustur.insert(temiz(s));
            }
        }
    }
    *AYAR.lock().unwrap() = a;
}

/// Ses ayarları ekranı için cihaz adları (5 sn'de bir, ayrı iş parçacığında: ALSA taraması yavaş olabilir)
fn cihazlari_tazele() {
    {
        let mut c = CIHAZLAR.lock().unwrap();
        if c.2.is_some_and(|t| t.elapsed() < Duration::from_secs(5)) {
            return;
        }
        c.2 = Some(Instant::now());
    }
    std::thread::spawn(|| {
        // Ses kartlarının ham/çok kanallı girdileri listede kalabalık yapmasın
        let gereksiz = |n: &str| {
            ["surround", "iec958", "dmix", "dsnoop", "front:", "rear:", "center_lfe:", "side:", "hw:", "plughw:"]
                .iter()
                .any(|x| n.contains(x))
        };
        let host = cpal::default_host();
        let mut g: Vec<String> = host
            .input_devices()
            .map(|l| l.filter_map(|d| d.name().ok()).filter(|n| !gereksiz(n.as_str())).collect())
            .unwrap_or_default();
        let mut c: Vec<String> = host
            .output_devices()
            .map(|l| l.filter_map(|d| d.name().ok()).filter(|n| !gereksiz(n.as_str())).collect())
            .unwrap_or_default();
        g.dedup();
        c.dedup();
        let mut k = CIHAZLAR.lock().unwrap();
        k.0 = g;
        k.1 = c;
    });
}

/// Ses donanımını kapat (oda dışında ve ses ekranı kapalıyken mikrofon bırakılsın)
fn donanimi_kapat() {
    SES_ACIK.store(false, Ordering::SeqCst);
    NESIL.fetch_add(1, Ordering::SeqCst);
    MIK_VAR.store(false, Ordering::SeqCst);
    MIK_SEVIYE.store(0, Ordering::SeqCst);
    ACIK.store(false, Ordering::SeqCst);
    CALMA.lock().unwrap().remove(DENEME);
}

/// Seçili mikrofon/hoparlör değiştiyse donanımı yeniden aç (bağlantılar ve gönderilen iz kalır)
fn donanimi_hazirla() {
    let istenen = {
        let a = AYAR.lock().unwrap();
        (a.giris.clone(), a.cikis.clone())
    };
    if SES_ACIK.load(Ordering::SeqCst) && *DONANIM.lock().unwrap() != istenen {
        SES_ACIK.store(false, Ordering::SeqCst);
        NESIL.fetch_add(1, Ordering::SeqCst);
    }
    ses_donanimini_baslat();
}

fn temiz(u: &str) -> String {
    u.replace('-', "").to_lowercase()
}

/* ---------- Ses donanımı (ayrı bir iş parçacığında; cpal akışları taşınamaz) ---------- */

/// Basit doğrusal örnekleme hızı dönüştürücü (sürekli akış için son örneği hatırlar)
struct Donustur {
    adim: f64,
    konum: f64,
    onceki: f32,
}

impl Donustur {
    fn new(giris: u32, cikis: u32) -> Self {
        Self { adim: giris as f64 / cikis as f64, konum: 0.0, onceki: 0.0 }
    }
    fn isle(&mut self, giris: &[f32], cikis: &mut Vec<f32>) {
        if giris.is_empty() {
            return;
        }
        while self.konum < giris.len() as f64 {
            let i = self.konum.floor() as isize;
            let f = (self.konum - i as f64) as f32;
            let a = if i - 1 < 0 { self.onceki } else { giris[(i - 1) as usize] };
            let b = giris[i as usize];
            cikis.push(a + (b - a) * f);
            self.konum += self.adim;
        }
        self.konum -= giris.len() as f64;
        self.onceki = *giris.last().unwrap();
    }
}

fn ses_donanimini_baslat() {
    if SES_ACIK.swap(true, Ordering::SeqCst) {
        return;
    }
    let nesil = NESIL.fetch_add(1, Ordering::SeqCst) + 1;
    let canli = move || SES_ACIK.load(Ordering::SeqCst) && NESIL.load(Ordering::SeqCst) == nesil;
    let (giris_ad, cikis_ad) = {
        let a = AYAR.lock().unwrap();
        (a.giris.clone(), a.cikis.clone())
    };
    *DONANIM.lock().unwrap() = (giris_ad.clone(), cikis_ad.clone());
    std::thread::spawn(move || {
        let host = cpal::default_host();
        let mut akislar: Vec<cpal::Stream> = vec![];
        MIK_VAR.store(false, Ordering::SeqCst);
        // Seçili cihaz (adıyla); yoksa ya da takılı değilse varsayılan
        let mut giris_cihaz: Option<cpal::Device> = None;
        if !giris_ad.is_empty() {
            giris_cihaz = host
                .input_devices()
                .ok()
                .and_then(|mut l| l.find(|d| d.name().ok().as_deref() == Some(giris_ad.as_str())));
        }
        let giris_cihaz = giris_cihaz.or_else(|| host.default_input_device());
        let mut cikis_cihaz: Option<cpal::Device> = None;
        if !cikis_ad.is_empty() {
            cikis_cihaz = host
                .output_devices()
                .ok()
                .and_then(|mut l| l.find(|d| d.name().ok().as_deref() == Some(cikis_ad.as_str())));
        }
        let cikis_cihaz = cikis_cihaz.or_else(|| host.default_output_device());
        // Mikrofon
        match giris_cihaz.and_then(|d| d.default_input_config().ok().map(|c| (d, c))) {
            Some((d, c)) => {
                let kanal = c.channels() as usize;
                let oran = c.sample_rate().0;
                let bicim = c.sample_format();
                let ayar: cpal::StreamConfig = c.into();
                let mut cev = Donustur::new(oran, ORAN);
                let mut ekle = move |veri: Vec<f32>| {
                    let mono: Vec<f32> = veri.chunks(kanal.max(1)).map(|c| c.iter().sum::<f32>() / c.len() as f32).collect();
                    let mut cikis = Vec::with_capacity(mono.len() * 2);
                    cev.isle(&mono, &mut cikis);
                    let mut m = MIKROFON.lock().unwrap();
                    m.extend(cikis);
                    let fazla = m.len().saturating_sub(ORAN as usize / 2);
                    m.drain(..fazla);
                };
                let hata = |e: cpal::StreamError| log(format!("Sesli sohbet: mikrofon hatası: {e}"));
                let akis = match bicim {
                    cpal::SampleFormat::F32 => d.build_input_stream(&ayar, move |v: &[f32], _: &_| ekle(v.to_vec()), hata, None),
                    cpal::SampleFormat::I16 => d.build_input_stream(
                        &ayar,
                        move |v: &[i16], _: &_| ekle(v.iter().map(|x| *x as f32 / 32768.0).collect()),
                        hata,
                        None,
                    ),
                    cpal::SampleFormat::U16 => d.build_input_stream(
                        &ayar,
                        move |v: &[u16], _: &_| ekle(v.iter().map(|x| (*x as f32 - 32768.0) / 32768.0).collect()),
                        hata,
                        None,
                    ),
                    _ => Err(cpal::BuildStreamError::StreamConfigNotSupported),
                };
                match akis {
                    Ok(a) => {
                        let _ = a.play();
                        akislar.push(a);
                        MIK_VAR.store(true, Ordering::SeqCst);
                    }
                    Err(e) => {
                        log(format!("Sesli sohbet: mikrofon açılamadı: {e}"));
                        hata_yaz("Mikrofon açılamadı");
                    }
                }
            }
            None => hata_yaz("Mikrofon bulunamadı"),
        }
        // Hoparlör: eşlerin sesini karıştırıp çal
        match cikis_cihaz.and_then(|d| d.default_output_config().ok().map(|c| (d, c))) {
            Some((d, c)) => {
                let kanal = c.channels() as usize;
                let oran = c.sample_rate().0;
                let bicim = c.sample_format();
                let ayar: cpal::StreamConfig = c.into();
                let mut cev = Donustur::new(ORAN, oran);
                let mut bekleyen: VecDeque<f32> = VecDeque::new();
                let mut doldur = move |cikis_n: usize| -> Vec<f32> {
                    // cikis_n kare için gereken 48 kHz örnek sayısı (biraz fazlası)
                    while bekleyen.len() < cikis_n {
                        let gerek = ((cikis_n - bekleyen.len()) as f64 * ORAN as f64 / oran as f64).ceil() as usize + 2;
                        let mut karisik = vec![0f32; gerek];
                        {
                            let mut c = CALMA.lock().unwrap();
                            for es in c.values_mut() {
                                // Gecikme birikmesin: 300 ms'den fazlasını at
                                let fazla = es.tampon.len().saturating_sub(ORAN as usize * 3 / 10);
                                es.tampon.drain(..fazla);
                                for (i, k) in karisik.iter_mut().enumerate() {
                                    match es.tampon.pop_front() {
                                        Some(s) => *k += s * es.kazanc,
                                        None => {
                                            let _ = i;
                                            break;
                                        }
                                    }
                                }
                            }
                        }
                        let mut yeni = Vec::with_capacity(cikis_n + 8);
                        cev.isle(&karisik, &mut yeni);
                        bekleyen.extend(yeni);
                    }
                    bekleyen.drain(..cikis_n).map(|s| s.clamp(-1.0, 1.0)).collect()
                };
                let hata = |e: cpal::StreamError| log(format!("Sesli sohbet: hoparlör hatası: {e}"));
                let akis = match bicim {
                    cpal::SampleFormat::F32 => d.build_output_stream(
                        &ayar,
                        move |v: &mut [f32], _: &_| {
                            let m = doldur(v.len() / kanal.max(1));
                            for (c, s) in v.chunks_mut(kanal.max(1)).zip(m) {
                                c.fill(s);
                            }
                        },
                        hata,
                        None,
                    ),
                    cpal::SampleFormat::I16 => d.build_output_stream(
                        &ayar,
                        move |v: &mut [i16], _: &_| {
                            let m = doldur(v.len() / kanal.max(1));
                            for (c, s) in v.chunks_mut(kanal.max(1)).zip(m) {
                                c.fill((s * 32767.0) as i16);
                            }
                        },
                        hata,
                        None,
                    ),
                    cpal::SampleFormat::U16 => d.build_output_stream(
                        &ayar,
                        move |v: &mut [u16], _: &_| {
                            let m = doldur(v.len() / kanal.max(1));
                            for (c, s) in v.chunks_mut(kanal.max(1)).zip(m) {
                                c.fill((s * 32767.0 + 32768.0) as u16);
                            }
                        },
                        hata,
                        None,
                    ),
                    _ => Err(cpal::BuildStreamError::StreamConfigNotSupported),
                };
                match akis {
                    Ok(a) => {
                        let _ = a.play();
                        akislar.push(a);
                    }
                    Err(e) => {
                        log(format!("Sesli sohbet: hoparlör açılamadı: {e}"));
                        hata_yaz("Hoparlör açılamadı");
                    }
                }
            }
            None => hata_yaz("Hoparlör bulunamadı"),
        }
        log("Sesli sohbet: ses donanımı açıldı.");
        while canli() {
            std::thread::sleep(Duration::from_millis(200));
        }
        drop(akislar);
        MIKROFON.lock().unwrap().clear();
        log("Sesli sohbet: ses donanımı kapandı.");
    });

    // Kodlayıcı: 20 ms'de bir mikrofondan 960 örnek al, Opus'a çevir, bütün eşlere gönder.
    // Konuşmuyorken sessizlik gönderilir (zamanlama bozulmasın, Opus'ta birkaç bayt).
    tauri::async_runtime::spawn(async move {
        let mut kodlayici = match opus::Encoder::new(ORAN, opus::Channels::Mono, opus::Application::Voip) {
            Ok(k) => k,
            Err(e) => {
                log(format!("Sesli sohbet: Opus açılamadı: {e}"));
                return;
            }
        };
        let _ = kodlayici.set_bitrate(opus::Bitrate::Bits(32_000));
        let mut aralik = tokio::time::interval(Duration::from_millis(20));
        aralik.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        let mut cikti = vec![0u8; 1500];
        // Kapı (0 kapalı .. 1 açık, tık sesi olmasın diye yumuşak), sesle açılmada bekleme, gösterge tepesi
        let mut kapi = 0f32;
        let mut tut: Option<Instant> = None;
        let mut tepe = 0f32;
        while canli() {
            aralik.tick().await;
            let mut cerceve = vec![0f32; CERCEVE];
            {
                let mut m = MIKROFON.lock().unwrap();
                if m.len() >= CERCEVE {
                    for (i, s) in m.drain(..CERCEVE).enumerate() {
                        cerceve[i] = s;
                    }
                }
            }
            let (kazanc, sesle, esik, kapali, deneme) = {
                let a = AYAR.lock().unwrap();
                (a.mik_kazanc, a.sesle, a.esik, a.mik_kapali || a.sagir, a.deneme)
            };
            let mut top = 0f32;
            for s in cerceve.iter_mut() {
                *s *= kazanc;
                top += *s * *s;
            }
            let rms = (top / CERCEVE as f32).sqrt();
            let seviye = ((20.0 * (rms + 1e-9).log10() + 60.0) / 60.0).clamp(0.0, 1.0);
            tepe = seviye.max(tepe - 0.03);
            MIK_SEVIYE.store(tepe.to_bits(), Ordering::SeqCst);
            let simdi = Instant::now();
            let acik = if kapali {
                false
            } else if sesle {
                if seviye >= esik {
                    tut = Some(simdi + Duration::from_millis(350));
                }
                tut.is_some_and(|t| simdi < t)
            } else {
                // Kendini dinlerken bas-konuşta tuşa basmadan duyulsun (o sırada kimseye gitmez)
                KONUS.load(Ordering::SeqCst) || deneme
            };
            ACIK.store(acik, Ordering::SeqCst);
            let hedef = if acik { 1.0 } else { 0.0 };
            let adim = 1.0 / (0.012 * ORAN as f32);
            for s in cerceve.iter_mut() {
                if kapi < hedef {
                    kapi = (kapi + adim).min(hedef);
                } else if kapi > hedef {
                    kapi = (kapi - adim).max(hedef);
                }
                *s *= kapi;
            }
            {
                let mut c = CALMA.lock().unwrap();
                if deneme {
                    let e = c.entry(DENEME.to_string()).or_default();
                    e.kazanc = 1.0;
                    e.tampon.extend(cerceve.iter().copied());
                } else {
                    c.remove(DENEME);
                }
            }
            if deneme || !ODADA.load(Ordering::SeqCst) {
                cerceve.fill(0.0);
            }
            let Some(iz) = IZ.lock().unwrap().clone() else { continue };
            if let Ok(n) = kodlayici.encode_float(&cerceve, &mut cikti) {
                let _ = iz
                    .write_sample(&Sample {
                        data: bytes::Bytes::copy_from_slice(&cikti[..n]),
                        duration: Duration::from_millis(20),
                        ..Default::default()
                    })
                    .await;
            }
        }
    });
}

fn hata_yaz(h: &str) {
    if let Ok(mut d) = DURUM.try_lock() {
        d.hata = h.to_string();
    }
}

/* ---------- Bağlantılar ---------- */

async fn baglanti_kur(uuid: &str) -> Result<Arc<RTCPeerConnection>, String> {
    let mut m = MediaEngine::default();
    m.register_default_codecs().map_err(|e| e.to_string())?;
    let mut kayit = Registry::new();
    kayit = register_default_interceptors(kayit, &mut m).map_err(|e| e.to_string())?;
    let api = APIBuilder::new().with_media_engine(m).with_interceptor_registry(kayit).build();
    // Aktarma sunucusu varsa sadece onun üzerinden (kimse IP'yi görmez); yoksa doğrudan
    let ayar = match crate::sunucu::ice_sunuculari().await {
        Ok(liste) => RTCConfiguration {
            ice_servers: liste
                .as_array()
                .cloned()
                .unwrap_or_default()
                .iter()
                .map(|s| RTCIceServer {
                    urls: match &s["urls"] {
                        Value::Array(a) => a.iter().filter_map(|x| x.as_str().map(String::from)).collect(),
                        Value::String(x) => vec![x.clone()],
                        _ => vec![],
                    }
                    .into_iter()
                    // webrtc-rs TLS'li "turns:" desteklemiyor
                    .filter(|u| !u.starts_with("turns:"))
                    .collect(),
                    username: metin(s, "username"),
                    credential: metin(s, "credential"),
                    ..Default::default()
                })
                .collect(),
            ice_transport_policy: RTCIceTransportPolicy::Relay,
            ..Default::default()
        },
        Err(_) => RTCConfiguration {
            ice_servers: vec![RTCIceServer {
                urls: vec!["stun:stun.l.google.com:19302".to_owned(), "stun:stun.cloudflare.com:3478".to_owned()],
                ..Default::default()
            }],
            ..Default::default()
        },
    };
    let pc = Arc::new(api.new_peer_connection(ayar).await.map_err(|e| e.to_string())?);

    // Gönderilen ses: herkese aynı iz
    let iz = {
        let mut g = IZ.lock().unwrap();
        g.get_or_insert_with(|| {
            Arc::new(TrackLocalStaticSample::new(
                RTCRtpCodecCapability {
                    mime_type: MIME_TYPE_OPUS.to_owned(),
                    clock_rate: 48000,
                    channels: 2,
                    sdp_fmtp_line: "minptime=10;useinbandfec=1".to_owned(),
                    rtcp_feedback: vec![],
                },
                "ses".to_owned(),
                "kcz".to_owned(),
            ))
        })
        .clone()
    };
    let gonderici = pc.add_track(iz as Arc<dyn TrackLocal + Send + Sync>).await.map_err(|e| e.to_string())?;
    tauri::async_runtime::spawn(async move {
        let mut b = vec![0u8; 1500];
        while gonderici.read(&mut b).await.is_ok() {}
    });

    // Gelen ses: Opus çöz, çalma tamponuna koy
    let kim = uuid.to_string();
    pc.on_track(Box::new(move |iz, _, _| {
        let kim = kim.clone();
        Box::pin(async move {
            let mut cozucu = match opus::Decoder::new(ORAN, opus::Channels::Mono) {
                Ok(c) => c,
                Err(_) => return,
            };
            let mut cikis = vec![0f32; 5760];
            while let Ok((paket, _)) = iz.read_rtp().await {
                if paket.payload.is_empty() {
                    continue;
                }
                let Ok(n) = cozucu.decode_float(&paket.payload, &mut cikis, false) else { continue };
                let tepe = cikis[..n].iter().fold(0f32, |a, s| a.max(s.abs()));
                let mut c = CALMA.lock().unwrap();
                let e = c.entry(kim.clone()).or_default();
                e.tampon.extend(&cikis[..n]);
                e.seviye = e.seviye * 0.8 + tepe * 0.2;
            }
        })
    }));

    let kime = uuid.to_string();
    pc.on_ice_candidate(Box::new(move |c: Option<RTCIceCandidate>| {
        let kime = kime.clone();
        Box::pin(async move {
            if let Some(c) = c {
                if let Ok(j) = c.to_json() {
                    if let Ok(v) = serde_json::to_string(&j) {
                        // Bekletmeden gönder (bağlantı kurulurken kilit tutuluyor olabilir)
                        tauri::async_runtime::spawn(async move {
                            let _ = sinyal_gonder(&kime, "aday", &v).await;
                        });
                    }
                }
            }
        })
    }));

    let kim = uuid.to_string();
    pc.on_peer_connection_state_change(Box::new(move |s: RTCPeerConnectionState| {
        let kim = kim.clone();
        Box::pin(async move {
            if s == RTCPeerConnectionState::Failed {
                // Ayrı görevde: kapatma sırasında bu olay gelirse kilit beklemesin
                tauri::async_runtime::spawn(async move {
                    let mut d = DURUM.lock().await;
                    if let Some(e) = d.esler.remove(&kim) {
                        let _ = e.pc.close().await;
                    }
                    CALMA.lock().unwrap().remove(&kim);
                });
            }
        })
    }));
    Ok(pc)
}

async fn sinyal_gonder(kime: &str, tur: &str, veri: &str) -> Sonuc<()> {
    let (u, s, _) = kimlik().await?;
    rpc(
        "ses_sinyal_gonder",
        json!({ "p_uuid": u, "p_sir": s, "p_kime": kime, "p_tur": tur, "p_veri": veri }),
        None,
    )
    .await
    .map_err(kimlik_hatasi)?;
    Ok(())
}

async fn es_kapat(d: &mut Durum, uuid: &str, bildir: bool) {
    if let Some(e) = d.esler.remove(uuid) {
        let _ = e.pc.close().await;
    }
    CALMA.lock().unwrap().remove(uuid);
    if bildir {
        let u = uuid.to_string();
        tauri::async_runtime::spawn(async move {
            let _ = sinyal_gonder(&u, "bitir", "-").await;
        });
    }
}

async fn teklif_ver(d: &mut Durum, uuid: &str) {
    let pc = match baglanti_kur(uuid).await {
        Ok(p) => p,
        Err(e) => {
            log(format!("Sesli sohbet: bağlantı kurulamadı: {e}"));
            return;
        }
    };
    let ad = d.odadakiler.get(uuid).map(|x| x.0.clone()).unwrap_or_else(|| "Oyuncu".into());
    d.esler.insert(uuid.to_string(), Es { pc: pc.clone(), ad, adaylar: vec![] });
    let sonuc = async {
        let t = pc.create_offer(None).await.map_err(|e| e.to_string())?;
        pc.set_local_description(t).await.map_err(|e| e.to_string())?;
        let yerel = pc.local_description().await.ok_or("yerel açıklama yok")?;
        let j = serde_json::to_string(&yerel).map_err(|e| e.to_string())?;
        sinyal_gonder(uuid, "teklif", &j).await
    }
    .await;
    if let Err(e) = sonuc {
        log(format!("Sesli sohbet: teklif gönderilemedi: {e}"));
        es_kapat(d, uuid, false).await;
    }
}

async fn sinyal_isle(d: &mut Durum, s: &Value) {
    let uuid = temiz(&metin(s, "gonderen"));
    let tur = metin(s, "tur");
    let veri = metin(s, "veri");
    if tur == "bitir" {
        es_kapat(d, &uuid, false).await;
        return;
    }
    if tur == "teklif" {
        // Sadece arkadaşlar açıksa yabancının bağlantı isteği yok sayılır (IP'imiz ona gitmez)
        if d.sadece_arkadas && !d.odadakiler.get(&uuid).is_some_and(|x| x.1) {
            return;
        }
        es_kapat(d, &uuid, false).await;
        let Ok(aciklama) = serde_json::from_str::<RTCSessionDescription>(&veri) else { return };
        let pc = match baglanti_kur(&uuid).await {
            Ok(p) => p,
            Err(_) => return,
        };
        let ad = d.odadakiler.get(&uuid).map(|x| x.0.clone()).unwrap_or_else(|| "Oyuncu".into());
        d.esler.insert(uuid.clone(), Es { pc: pc.clone(), ad, adaylar: vec![] });
        let sonuc = async {
            pc.set_remote_description(aciklama).await.map_err(|e| e.to_string())?;
            let c = pc.create_answer(None).await.map_err(|e| e.to_string())?;
            pc.set_local_description(c).await.map_err(|e| e.to_string())?;
            let yerel = pc.local_description().await.ok_or("yerel açıklama yok")?;
            let j = serde_json::to_string(&yerel).map_err(|e| e.to_string())?;
            sinyal_gonder(&uuid, "cevap", &j).await
        }
        .await;
        match sonuc {
            Ok(()) => {
                if let Some(e) = d.esler.get_mut(&uuid) {
                    for a in std::mem::take(&mut e.adaylar) {
                        let _ = e.pc.add_ice_candidate(a).await;
                    }
                }
            }
            Err(e) => {
                log(format!("Sesli sohbet: cevap verilemedi: {e}"));
                es_kapat(d, &uuid, false).await;
            }
        }
        return;
    }
    let Some(e) = d.esler.get_mut(&uuid) else { return };
    if tur == "cevap" {
        if let Ok(aciklama) = serde_json::from_str::<RTCSessionDescription>(&veri) {
            if e.pc.set_remote_description(aciklama).await.is_ok() {
                for a in std::mem::take(&mut e.adaylar) {
                    let _ = e.pc.add_ice_candidate(a).await;
                }
            }
        }
    } else if tur == "aday" {
        if let Ok(a) = serde_json::from_str::<RTCIceCandidateInit>(&veri) {
            if e.pc.remote_description().await.is_some() {
                let _ = e.pc.add_ice_candidate(a).await;
            } else {
                e.adaylar.push(a);
            }
        }
    }
}

async fn odadan_cik(d: &mut Durum) {
    let hepsi: Vec<String> = d.esler.keys().cloned().collect();
    for u in hepsi {
        es_kapat(d, &u, true).await;
    }
    if d.oda.take().is_some() {
        tauri::async_runtime::spawn(async {
            if let Ok((u, s, _)) = kimlik().await {
                let _ = rpc("ses_ayril", json!({ "p_uuid": u, "p_sir": s }), None).await;
            }
        });
    }
    d.odadakiler.clear();
    d.oda_tamam = false;
    ODADA.store(false, Ordering::SeqCst);
    donanimi_kapat();
    *IZ.lock().unwrap() = None;
    KONUS.store(false, Ordering::SeqCst);
}

/// Oyuna durum: odadakiler, kim konuşuyor, mikrofon seviyesi, cihazlar (ses ekranı açıkken sık)
fn durum_yaz(d: &mut Durum) {
    let ekran = AYAR.lock().unwrap().ekran;
    let simdi = Instant::now();
    let aralik = Duration::from_millis(if ekran { 90 } else { 450 });
    if d.son_durum.is_some_and(|t| simdi - t < aralik) {
        return;
    }
    d.son_durum = Some(simdi);
    let (sagir, sustur) = {
        let a = AYAR.lock().unwrap();
        (a.sagir, a.sustur.clone())
    };
    let seviyeler: HashMap<String, (f32, f32)> =
        CALMA.lock().unwrap().iter().map(|(u, e)| (u.clone(), (e.seviye, e.kazanc))).collect();
    let mut konusanlar = vec![];
    let mut liste = vec![];
    let mut bagli = 0u32;
    for e in d.esler.values() {
        if e.pc.connection_state() == RTCPeerConnectionState::Connected {
            bagli += 1;
        }
    }
    for (u, (ad, arkadas)) in &d.odadakiler {
        if *u == d.ben {
            continue;
        }
        let es_bagli = d.esler.get(u).is_some_and(|e| e.pc.connection_state() == RTCPeerConnectionState::Connected);
        let (s, k) = seviyeler.get(u).copied().unwrap_or((0.0, 0.0));
        let konus = es_bagli && !sagir && !sustur.contains(u) && s > 0.03 && k > 0.01;
        if konus {
            konusanlar.push(ad.clone());
        }
        liste.push(json!({ "u": u, "ad": ad, "arkadas": arkadas, "bagli": es_bagli, "konus": konus }));
    }
    let deneme = AYAR.lock().unwrap().deneme;
    let mut ek = json!({
        "oda": d.oda.is_some() && d.oda_tamam,
        "odada": liste,
        "mik": (f32::from_bits(MIK_SEVIYE.load(Ordering::SeqCst)) * 1000.0).round() / 1000.0,
        "acik": ACIK.load(Ordering::SeqCst) && ODADA.load(Ordering::SeqCst) && !deneme,
        "mikVar": MIK_VAR.load(Ordering::SeqCst),
        "aktarma": d.aktarma,
    });
    if ekran {
        cihazlari_tazele();
        let c = CIHAZLAR.lock().unwrap();
        ek["girisler"] = Value::Array(c.0.iter().map(|n| json!({ "id": n, "ad": n })).collect());
        ek["cikislar"] = Value::Array(c.1.iter().map(|n| json!({ "id": n, "ad": n })).collect());
    }
    let hata = Some(d.hata.clone()).filter(|h| !h.is_empty());
    crate::sunucu::ses_durum_yaz(bagli, konusanlar, hata, Some(ek));
}

/// Oyunun yazdığı ses durumu (kcz-ses.json) her geldiğinde çağrılır (5 kez/sn)
pub fn guncelle(v: Value) {
    ayar_al(&v);
    if ISLENIYOR.swap(true, Ordering::SeqCst) {
        // Önceki tur bitmedi: sadece bas-konuş durumunu güncel tut (ayarlar yukarıda alındı)
        KONUS.store(v["konus"].as_bool().unwrap_or(false), Ordering::SeqCst);
        return;
    }
    tauri::async_runtime::spawn(async move {
        let mut d = DURUM.lock().await;
        tur(&mut d, &v).await;
        drop(d);
        ISLENIYOR.store(false, Ordering::SeqCst);
    });
}

async fn tur(d: &mut Durum, v: &Value) {
    let aktif = v["aktif"].as_bool().unwrap_or(false);
    let sunucu = metin(v, "sunucu");
    let ben = temiz(&metin(v, "ben"));
    let ekran = v["ekran"].as_bool().unwrap_or(false);
    if !aktif || sunucu.is_empty() || ben.is_empty() {
        if d.oda.is_some() {
            odadan_cik(d).await;
        }
        if ekran {
            // Sunucuda değil ama ses ayarları açık: mikrofon seviyesi ve "kendini dinle" için donanım açık
            donanimi_hazirla();
            durum_yaz(d);
        } else if SES_ACIK.load(Ordering::SeqCst) {
            donanimi_kapat();
        }
        return;
    }
    if d.oda.as_deref().is_some_and(|o| o != sunucu) {
        odadan_cik(d).await;
    }
    d.oda = Some(sunucu.clone());
    d.ben = ben.clone();
    // Aktarma sunucusu yoksa yabancılarla hiç bağlanma (IP gitmesin)
    let aktarma_var = crate::sunucu::ice_sunuculari().await.is_ok();
    d.aktarma = aktarma_var;
    d.sadece_arkadas = v["sadeceArkadas"].as_bool().unwrap_or(true) || !aktarma_var;
    donanimi_hazirla();
    ODADA.store(true, Ordering::SeqCst);
    KONUS.store(v["konus"].as_bool().unwrap_or(false), Ordering::SeqCst);
    let simdi = Instant::now();

    // Odaya katıl / odadakileri tazele (5 sn'de bir)
    if d.son_katil.is_none_or(|t| simdi - t > Duration::from_secs(5)) {
        d.son_katil = Some(simdi);
        let sonuc = async {
            let (u, s, _) = kimlik().await?;
            rpc("ses_katil", json!({ "p_uuid": u, "p_sir": s, "p_oda": sunucu }), None)
                .await
                .map_err(kimlik_hatasi)
        }
        .await;
        match sonuc {
            Ok(l) => {
                d.odadakiler = l
                    .as_array()
                    .map(|a| {
                        a.iter()
                            .map(|x| (temiz(&metin(x, "mc_uuid")), (metin(x, "ad"), x["arkadas"].as_bool().unwrap_or(false))))
                            .collect()
                    })
                    .unwrap_or_default();
                d.oda_tamam = true;
                if d.hata.contains("bağlanılamadı") || d.hata.contains("güncellenmedi") {
                    d.hata.clear();
                }
            }
            Err(e) => {
                d.hata = if e.contains("güncellenmedi") { "Sunucu güncellenmedi".into() } else { "Sesli sohbete bağlanılamadı".into() };
            }
        }
    }

    // Gelen bağlantı mesajları (saniyede bir)
    if d.son_sinyal.is_none_or(|t| simdi - t > Duration::from_millis(900)) {
        d.son_sinyal = Some(simdi);
        let sonuc = async {
            let (u, s, _) = kimlik().await?;
            rpc("ses_sinyalleri_al", json!({ "p_uuid": u, "p_sir": s }), None)
                .await
                .map_err(kimlik_hatasi)
        }
        .await;
        if let Ok(l) = sonuc {
            for s in l.as_array().cloned().unwrap_or_default() {
                sinyal_isle(d, &s).await;
            }
        }
    }

    // Yakındakiler: kime bağlanılacak, ses ne kadar açık
    // Grup sesinde mesafe yok: odadaki herkes yanındaymış gibi duyulur
    let yakin: HashMap<String, f64> = if v["grup"].as_bool().unwrap_or(false) {
        d.odadakiler.keys().filter(|u| **u != d.ben).map(|u| (u.clone(), 0.0)).collect()
    } else {
        v["yakinlar"]
            .as_array()
            .map(|a| a.iter().map(|y| (temiz(&metin(y, "uuid")), y["mesafe"].as_f64().unwrap_or(0.0))).collect())
            .unwrap_or_default()
    };
    let mut adaylar: Vec<(&String, &f64)> =
        yakin
            .iter()
            .filter(|(u, m)| {
                **m <= BAGLAN && d.odadakiler.get(*u).is_some_and(|x| !d.sadece_arkadas || x.1)
            })
            .collect();
    adaylar.sort_by(|a, b| a.1.partial_cmp(b.1).unwrap_or(std::cmp::Ordering::Equal));
    let adaylar: Vec<String> = adaylar.into_iter().take(EN_FAZLA).map(|(u, _)| u.clone()).collect();
    for u in adaylar {
        // Teklifi UUID'si küçük olan verir (ses.js ile aynı kural)
        if !d.esler.contains_key(&u) && d.ben < u {
            teklif_ver(d, &u).await;
        }
    }
    let kapat: Vec<String> = d
        .esler
        .keys()
        .filter(|u| {
            let yabanci = d.sadece_arkadas && d.odadakiler.get(*u).is_some_and(|x| !x.1);
            yakin.get(*u).copied().unwrap_or(f64::INFINITY) > KOP || yabanci
        })
        .cloned()
        .collect();
    for u in kapat {
        es_kapat(d, &u, true).await;
    }
    {
        // Mesafe × kişi sesi × herkesin sesi (sağırken sıfır)
        let a = AYAR.lock().unwrap().clone();
        let mut c = CALMA.lock().unwrap();
        for (u, e) in c.iter_mut() {
            if u == DENEME {
                continue;
            }
            let m = yakin.get(u).copied().unwrap_or(f64::INFINITY) as f32;
            let k = (1.0 - m / MESAFE).max(0.0);
            let kisi = if a.sustur.contains(u) { 0.0 } else { a.kisi_ses.get(u).copied().unwrap_or(1.0) };
            e.kazanc = if a.sagir { 0.0 } else { (k * k * 1.15 * kisi * a.genel).min(3.0) };
        }
    }

    // Kim konuşuyor, odadakiler → oyuna (yarım saniyede bir; ses ekranı açıkken daha sık)
    durum_yaz(d);
}

/// Oyun kapanınca
pub fn kapat() {
    tauri::async_runtime::spawn(async {
        let mut d = DURUM.lock().await;
        odadan_cik(&mut d).await;
        d.hata.clear();
    });
}
