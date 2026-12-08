// Klip kaydı için oyun sesi (sadece Windows).
// Önce Windows'un "tek uygulamanın sesini yakala" özelliğiyle yalnızca oyunun (ve alt süreçlerinin)
// sesi alınır (Windows 10 2004 ve sonrası): Discord konuşmaları, müzik çalar vb. klibe girmez.
// Olmazsa hoparlöre giden bütün ses alınır. Mikrofon ayrı bir kayıtla tutulur (SesKaydi::mikrofon).
// Son ~135 sn bellekte tutulur (48 kHz stereo 16 bit ≈ 26 MB kayıt başına).
//
// Zaman: her ses paketinin yeri "1970'ten beri mikrosaniye" saatine göre bulunur; FFmpeg'in RTCTIME'ı
// da aynı saat olduğu için görüntüyle hizalı kalır. Sessizlikte Windows paket göndermez, aradaki
// boşluk sessizlikle doldurulur.
use std::collections::VecDeque;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

pub const HIZ: u32 = 48_000;
const KANAL: usize = 2;
/// En uzun klip 120 sn + kaydederken bekleme payı
const SAKLA_KARE: usize = HIZ as usize * 135;

/// Neyin sesi alınıyor
#[derive(Clone)]
enum Hedef {
    /// Bir sürecin (ve alt süreçlerinin) sesi; olmazsa hoparlöre giden bütün ses
    Surec(Option<u32>),
    /// Mikrofon (Windows aygıt kimliği; boş = varsayılan mikrofon)
    Mikrofon(String),
}

/// Bilgisayardaki mikrofonlar: (kimlik, ad)
pub fn mikrofonlar() -> Vec<(String, String)> {
    use wasapi::*;
    let _ = initialize_mta();
    let Ok(e) = DeviceEnumerator::new() else { return vec![] };
    let Ok(liste) = e.get_device_collection(Direction::Capture) else { return vec![] };
    let n = liste.get_nbr_devices().unwrap_or(0);
    (0..n)
        .filter_map(|i| {
            let a = liste.get_device_at_index(i).ok()?;
            Some((a.get_id().ok()?, a.get_friendlyname().unwrap_or_else(|_| "Mikrofon".into())))
        })
        .collect()
}
/// Beklenen yerden bu kadar (µs) sapan paket boşluk/taşma sayılır ve düzeltilir
const SAPMA_US: i64 = 40_000;

/// Şimdiki zaman: 1970'ten beri mikrosaniye (FFmpeg'in RTCTIME'ı ile aynı saat)
pub fn simdi_us() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_micros() as i64).unwrap_or(0)
}

fn kare_say(us: i64) -> i64 {
    (us as i128 * HIZ as i128 / 1_000_000) as i64
}

#[derive(Default)]
struct Tampon {
    /// Mutlak 0. karenin zamanı (µs); None: henüz ses gelmedi
    t0: Option<i64>,
    /// Tampondaki ilk karenin mutlak sırası
    ilk: u64,
    /// Stereo, iç içe (sol, sağ, sol, sağ…)
    ornek: VecDeque<i16>,
}

impl Tampon {
    fn kare_zamani(&self, kare: u64) -> i64 {
        self.t0.unwrap_or(0) + (kare as i128 * 1_000_000 / HIZ as i128) as i64
    }

    fn son_kare(&self) -> u64 {
        self.ilk + (self.ornek.len() / KANAL) as u64
    }

    /// bas_us anında başlayan paketi ekler
    fn ekle(&mut self, bas_us: i64, veri: &[i16]) {
        if veri.len() < KANAL {
            return;
        }
        if self.t0.is_none() {
            self.t0 = Some(bas_us);
            self.ornek.extend(veri);
            return;
        }
        let fark = bas_us - self.kare_zamani(self.son_kare());
        let mut atla = 0usize;
        if fark > SAPMA_US {
            // Sessizlikte paket gelmedi: boşluğu sessizlikle doldur
            let eksik = kare_say(fark).min(SAKLA_KARE as i64) as usize;
            self.ornek.extend(std::iter::repeat_n(0i16, eksik * KANAL));
        } else if fark < -SAPMA_US {
            // Ses kartının saati biraz hızlı (ya da paketler toplu geldi): fazlasını at
            atla = (kare_say(-fark) as usize * KANAL).min(veri.len());
        }
        self.ornek.extend(&veri[atla..]);
        let fazla = (self.ornek.len() / KANAL).saturating_sub(SAKLA_KARE);
        if fazla > 0 {
            self.ornek.drain(..fazla * KANAL);
            self.ilk += fazla as u64;
        }
    }

    /// [bas_us, bit_us) aralığının sesi; olmayan yerler sessiz
    fn aralik(&self, bas_us: i64, bit_us: i64) -> Vec<i16> {
        let n = kare_say((bit_us - bas_us).max(0)) as usize;
        let mut cikti = vec![0i16; n * KANAL];
        let Some(t0) = self.t0 else { return cikti };
        let bas_kare = kare_say(bas_us - t0);
        let ilk = self.ilk as i64;
        let son = self.son_kare() as i64;
        // Kopyalanacak ortak bölüm
        let a = bas_kare.max(ilk);
        let b = (bas_kare + n as i64).min(son);
        if a >= b {
            return cikti;
        }
        let (s1, s2) = self.ornek.as_slices();
        let kaynak_bas = ((a - ilk) as usize) * KANAL;
        let hedef_bas = ((a - bas_kare) as usize) * KANAL;
        let uzunluk = ((b - a) as usize) * KANAL;
        for i in 0..uzunluk {
            let j = kaynak_bas + i;
            cikti[hedef_bas + i] = if j < s1.len() { s1[j] } else { s2[j - s1.len()] };
        }
        cikti
    }
}

/// 16 bit stereo 48 kHz WAV dosyası
pub fn wav_yap(ornek: &[i16]) -> Vec<u8> {
    let veri_boyu = (ornek.len() * 2) as u32;
    let mut v = Vec::with_capacity(44 + veri_boyu as usize);
    v.extend_from_slice(b"RIFF");
    v.extend_from_slice(&(36 + veri_boyu).to_le_bytes());
    v.extend_from_slice(b"WAVEfmt ");
    v.extend_from_slice(&16u32.to_le_bytes());
    v.extend_from_slice(&1u16.to_le_bytes()); // PCM
    v.extend_from_slice(&(KANAL as u16).to_le_bytes());
    v.extend_from_slice(&HIZ.to_le_bytes());
    v.extend_from_slice(&(HIZ * KANAL as u32 * 2).to_le_bytes());
    v.extend_from_slice(&((KANAL * 2) as u16).to_le_bytes());
    v.extend_from_slice(&16u16.to_le_bytes());
    v.extend_from_slice(b"data");
    v.extend_from_slice(&veri_boyu.to_le_bytes());
    for s in ornek {
        v.extend_from_slice(&s.to_le_bytes());
    }
    v
}

/// Arka planda çalışan ses yakalama. Bırakılınca (drop) durur.
pub struct SesKaydi {
    dur: Arc<AtomicBool>,
    tampon: Arc<Mutex<Tampon>>,
    /// "oyun" (sadece oyunun sesi), "sistem" (bütün ses), "mikrofon" ya da "" (henüz başlamadı / yok)
    kaynak: Arc<Mutex<&'static str>>,
}

impl SesKaydi {
    /// pid: sesi alınacak süreç, alt süreçleriyle birlikte (None ise doğrudan bütün ses)
    pub fn baslat(pid: Option<u32>) -> SesKaydi {
        Self::kur(Hedef::Surec(pid))
    }

    /// Mikrofon (boş kimlik = Windows'un varsayılan mikrofonu)
    pub fn mikrofon(cihaz: &str) -> SesKaydi {
        Self::kur(Hedef::Mikrofon(cihaz.to_string()))
    }

    fn kur(hedef: Hedef) -> SesKaydi {
        let dur = Arc::new(AtomicBool::new(false));
        let tampon = Arc::new(Mutex::new(Tampon::default()));
        let kaynak = Arc::new(Mutex::new(""));
        let (d, t, k) = (dur.clone(), tampon.clone(), kaynak.clone());
        let _ = std::thread::Builder::new().name("klip-ses".into()).spawn(move || {
            let mut hata_sayisi = 0u32;
            while !d.load(Ordering::SeqCst) {
                match yakala(&hedef, &d, &t, &k) {
                    Ok(()) => break,
                    Err(e) => {
                        hata_sayisi += 1;
                        *k.lock().unwrap() = "";
                        if hata_sayisi <= 3 || hata_sayisi % 30 == 0 {
                            crate::ortak::log(format!("Klip sesi alınamadı ({e}), tekrar denenecek."));
                        }
                        // Ses aygıtı değiştiyse kısa süre sonra yeniden kurulur
                        for _ in 0..20 {
                            if d.load(Ordering::SeqCst) {
                                break;
                            }
                            std::thread::sleep(Duration::from_millis(100));
                        }
                    }
                }
            }
        });
        SesKaydi { dur, tampon, kaynak }
    }

    pub fn kaynak(&self) -> &'static str {
        *self.kaynak.lock().unwrap()
    }

    /// [bas_us, bit_us) aralığının WAV dosyası
    pub fn wav(&self, bas_us: i64, bit_us: i64) -> Vec<u8> {
        let ornek = self.tampon.lock().unwrap().aralik(bas_us, bit_us);
        wav_yap(&ornek)
    }

    pub fn durdur(&self) {
        self.dur.store(true, Ordering::SeqCst);
    }
}

impl Drop for SesKaydi {
    fn drop(&mut self) {
        self.durdur();
    }
}

/// Yakalama döngüsü: durdurulunca Ok, aygıt hatasında Err (dışarıdaki döngü yeniden dener)
fn yakala(hedef: &Hedef, dur: &AtomicBool, tampon: &Mutex<Tampon>, kaynak: &Mutex<&'static str>) -> Result<(), String> {
    use wasapi::*;
    let _ = initialize_mta();
    let bicim = WaveFormat::new(32, 32, SampleType::Float, HIZ as usize, KANAL, None);
    let kur = |mut istemci: AudioClient| -> Result<AudioClient, String> {
        let kip = StreamMode::EventsShared { autoconvert: true, buffer_duration_hns: 200_000 };
        istemci.initialize_client(&bicim, Direction::Capture, kip, None).map_err(|e| e.to_string())?;
        Ok(istemci)
    };
    let (istemci, tur) = match hedef {
        Hedef::Mikrofon(cihaz) => {
            let e = DeviceEnumerator::new().map_err(|e| e.to_string())?;
            // Seçilen mikrofon takılı değilse varsayılan
            let aygit = match (!cihaz.is_empty()).then(|| e.get_device(cihaz)) {
                Some(Ok(a)) => a,
                _ => e.get_default_device(Direction::Capture).map_err(|e| e.to_string())?,
            };
            (kur(aygit.get_iaudioclient().map_err(|e| e.to_string())?)?, "mikrofon")
        }
        Hedef::Surec(pid) => {
            // 1) Sadece o sürecin (oyunun) sesi
            let mut secilen: Option<(AudioClient, &'static str)> = None;
            if let Some(p) = pid {
                match AudioClient::new_application_loopback_client(*p, true).map_err(|e| e.to_string()).and_then(kur) {
                    Ok(i) => secilen = Some((i, "oyun")),
                    Err(e) => crate::ortak::log(format!("Klip: sadece oyun sesi alınamadı ({e}), bütün ses kaydedilecek.")),
                }
            }
            // 2) Hoparlöre giden bütün ses
            match secilen {
                Some(s) => s,
                None => {
                    let aygit = DeviceEnumerator::new()
                        .and_then(|e| e.get_default_device(Direction::Render))
                        .map_err(|e| e.to_string())?;
                    (kur(aygit.get_iaudioclient().map_err(|e| e.to_string())?)?, "sistem")
                }
            }
        }
    };
    let olay = istemci.set_get_eventhandle().map_err(|e| e.to_string())?;
    let yakalayici = istemci.get_audiocaptureclient().map_err(|e| e.to_string())?;
    istemci.start_stream().map_err(|e| e.to_string())?;
    *kaynak.lock().unwrap() = tur;
    crate::ortak::log(format!(
        "Klip sesi: {}",
        match tur {
            "oyun" => "sadece oyunun sesi kaydediliyor",
            "mikrofon" => "mikrofon kaydediliyor",
            _ => "bilgisayarın bütün sesi kaydediliyor",
        }
    ));
    let bayt_kare = 4 * KANAL;
    let mut kuyruk: VecDeque<u8> = VecDeque::new();
    let mut ornek: Vec<i16> = Vec::new();
    while !dur.load(Ordering::SeqCst) {
        // Sessizlikte olay gelmeyebilir: zaman aşımı hata değil
        let _ = olay.wait_for_event(200);
        loop {
            let n = yakalayici.get_next_packet_size().map_err(|e| e.to_string())?.unwrap_or(0);
            if n == 0 {
                break;
            }
            kuyruk.clear();
            let bilgi = yakalayici.read_from_device_to_deque(&mut kuyruk).map_err(|e| e.to_string())?;
            let kare = kuyruk.len() / bayt_kare;
            if kare == 0 {
                continue;
            }
            // Paketin başladığı an: şimdi eksi paketin süresi
            let bas = simdi_us() - (kare as i64 * 1_000_000 / HIZ as i64);
            ornek.clear();
            if bilgi.flags.silent {
                ornek.resize(kare * KANAL, 0);
            } else {
                let (a, b) = kuyruk.as_slices();
                let mut bayt = [0u8; 4];
                let mut i = 0usize;
                let toplam = kare * KANAL;
                while ornek.len() < toplam {
                    for (k, h) in bayt.iter_mut().enumerate() {
                        let j = i + k;
                        *h = if j < a.len() { a[j] } else { b[j - a.len()] };
                    }
                    let f = f32::from_le_bytes(bayt);
                    ornek.push((f.clamp(-1.0, 1.0) * 32767.0) as i16);
                    i += 4;
                }
            }
            tampon.lock().unwrap().ekle(bas, &ornek);
        }
    }
    let _ = istemci.stop_stream();
    Ok(())
}

#[cfg(test)]
mod testler {
    use super::*;

    fn paket(kare: usize, deger: i16) -> Vec<i16> {
        vec![deger; kare * KANAL]
    }

    #[test]
    fn bosluk_sessizlikle_dolar() {
        let mut t = Tampon::default();
        t.ekle(1_000_000, &paket(480, 7)); // 10 ms
        // 100 ms sonra yeni paket: arada 90 ms sessizlik olmalı
        t.ekle(1_110_000, &paket(480, 9));
        let s = t.aralik(1_000_000, 1_120_000);
        assert_eq!(s.len(), kare_say(120_000) as usize * KANAL);
        assert_eq!(s[0], 7);
        assert_eq!(s[kare_say(50_000) as usize * KANAL], 0);
        assert_eq!(s[kare_say(115_000) as usize * KANAL], 9);
    }

    #[test]
    fn kucuk_sapma_ardarda_eklenir() {
        let mut t = Tampon::default();
        t.ekle(0, &paket(480, 1));
        t.ekle(15_000, &paket(480, 2)); // beklenen 10 ms, 5 ms geç: boşluk yok
        assert_eq!(t.ornek.len(), 960 * KANAL);
    }

    #[test]
    fn aralik_disi_sessiz() {
        let mut t = Tampon::default();
        t.ekle(5_000_000, &paket(4800, 3)); // 100 ms
        let s = t.aralik(4_900_000, 5_200_000);
        assert_eq!(s[0], 0);
        assert_eq!(s[kare_say(150_000) as usize * KANAL], 3);
        assert_eq!(*s.last().unwrap(), 0);
    }

    #[test]
    fn eski_ses_atilir() {
        let mut t = Tampon::default();
        let sn = HIZ as usize;
        for i in 0..140 {
            t.ekle(i as i64 * 1_000_000, &paket(sn, i as i16));
        }
        assert_eq!(t.ornek.len() / KANAL, SAKLA_KARE);
        // En eski 5 sn atıldı: 139. saniye hâlâ var, 2. saniye yok
        let s = t.aralik(139_000_000, 139_500_000);
        assert_eq!(s[0], 139);
        let eski = t.aralik(2_000_000, 2_100_000);
        assert!(eski.iter().all(|x| *x == 0));
    }
}
