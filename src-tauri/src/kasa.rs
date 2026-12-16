// Gizli bilgilerin (Microsoft girişi, sunucu şifreleri, KCZ oturumu) saklandığı kasa.
// Windows: Kimlik Bilgisi Yöneticisi. Linux: Secret Service (GNOME Keyring / KWallet).
// 12-16: Linux'ta Secret Service yoksa ("DBus error: The name is not activatable" gibi) launcher hiçbir şeyi
// saklayamıyordu: şifre kaydedilmiyor, her açılışta yeniden giriş gerekiyordu. O zaman kullanıcı klasöründe
// şifreli bir dosyaya yazılır (AES-256-GCM; anahtarı yanındaki, sadece bu kullanıcının okuyabildiği dosyada).
// Bu, sistem kasası kadar güçlü değildir ama düz metin değildir; kasa sonradan kurulursa yeni kayıtlar oraya gider.

pub struct Entry {
    #[allow(dead_code)]
    ad: String,
    kasa: Option<keyring::Entry>,
}

impl Entry {
    pub fn new(servis: &str, ad: &str) -> Result<Entry, String> {
        match keyring::Entry::new(servis, ad) {
            Ok(k) => Ok(Entry { ad: format!("{servis}|{ad}"), kasa: Some(k) }),
            #[cfg(target_os = "linux")]
            Err(_) => Ok(Entry { ad: format!("{servis}|{ad}"), kasa: None }),
            #[cfg(not(target_os = "linux"))]
            Err(e) => Err(e.to_string()),
        }
    }

    pub fn set_password(&self, deger: &str) -> Result<(), String> {
        let sonuc = match &self.kasa {
            Some(k) => k.set_password(deger).map_err(|e| e.to_string()),
            None => Err("kasa yok".into()),
        };
        yedek_yaz(&self.ad, deger, sonuc)
    }

    pub fn get_password(&self) -> Result<String, String> {
        let sonuc = match &self.kasa {
            Some(k) => k.get_password().map_err(|e| e.to_string()),
            None => Err("kasa yok".into()),
        };
        yedek_oku(&self.ad, sonuc)
    }

    pub fn delete_credential(&self) -> Result<(), String> {
        let sonuc = match &self.kasa {
            Some(k) => k.delete_credential().map_err(|e| e.to_string()),
            None => Err("kasa yok".into()),
        };
        yedek_sil(&self.ad, sonuc)
    }
}

#[cfg(target_os = "linux")]
fn yedek_yaz(ad: &str, deger: &str, sonuc: Result<(), String>) -> Result<(), String> {
    match sonuc {
        // Sistem kasası çalıştıysa eski dosya kaydı kalmasın
        Ok(()) => {
            dosya::sil(ad);
            Ok(())
        }
        Err(e) => {
            dosya::uyar(&e);
            dosya::yaz(ad, deger)
        }
    }
}

#[cfg(target_os = "linux")]
fn yedek_oku(ad: &str, sonuc: Result<String, String>) -> Result<String, String> {
    match sonuc {
        Ok(x) => Ok(x),
        Err(_) => dosya::oku(ad).ok_or_else(|| "Kayıt yok".to_string()),
    }
}

#[cfg(target_os = "linux")]
fn yedek_sil(ad: &str, sonuc: Result<(), String>) -> Result<(), String> {
    if dosya::sil(ad) {
        Ok(())
    } else {
        sonuc
    }
}

#[cfg(not(target_os = "linux"))]
fn yedek_yaz(_ad: &str, _deger: &str, sonuc: Result<(), String>) -> Result<(), String> {
    sonuc
}

#[cfg(not(target_os = "linux"))]
fn yedek_oku(_ad: &str, sonuc: Result<String, String>) -> Result<String, String> {
    sonuc
}

#[cfg(not(target_os = "linux"))]
fn yedek_sil(_ad: &str, sonuc: Result<(), String>) -> Result<(), String> {
    sonuc
}

#[cfg(target_os = "linux")]
mod dosya {
    use aes_gcm::aead::{Aead, AeadCore, KeyInit, OsRng};
    use aes_gcm::{Aes256Gcm, Key, Nonce};
    use base64::Engine;
    use std::collections::BTreeMap;
    use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};
    use std::path::PathBuf;
    use std::sync::Mutex;

    static KILIT: Mutex<()> = Mutex::new(());
    static UYARILDI: std::sync::Once = std::sync::Once::new();
    const B64: base64::engine::GeneralPurpose = base64::engine::general_purpose::STANDARD;

    fn klasor() -> PathBuf {
        crate::ortak::kullanici_klasoru().join("kasa")
    }

    pub fn uyar(neden: &str) {
        UYARILDI.call_once(|| {
            crate::ortak::log(format!("Sistem anahtar kasası kullanılamadı ({neden}); gizli bilgiler şifreli dosyada saklanacak."));
        });
    }

    fn gizli_yaz(yol: &PathBuf, veri: &[u8]) -> bool {
        use std::io::Write;
        let gecici = yol.with_extension("tmp");
        let _ = std::fs::remove_file(&gecici);
        let tamam = std::fs::OpenOptions::new()
            .write(true)
            .create_new(true)
            .mode(0o600)
            .open(&gecici)
            .and_then(|mut f| f.write_all(veri).and_then(|_| f.sync_all()))
            .is_ok();
        tamam && std::fs::rename(&gecici, yol).is_ok()
    }

    fn anahtar(olustur: bool) -> Option<Aes256Gcm> {
        let k = klasor();
        let yol = k.join("anahtar");
        if let Ok(b) = std::fs::read(&yol) {
            if b.len() == 32 {
                return Some(Aes256Gcm::new(Key::<Aes256Gcm>::from_slice(&b)));
            }
        }
        if !olustur {
            return None;
        }
        std::fs::create_dir_all(&k).ok()?;
        let _ = std::fs::set_permissions(&k, std::fs::Permissions::from_mode(0o700));
        let yeni = Aes256Gcm::generate_key(OsRng);
        if !gizli_yaz(&yol, yeni.as_slice()) {
            return None;
        }
        Some(Aes256Gcm::new(&yeni))
    }

    fn tablo() -> BTreeMap<String, String> {
        std::fs::read_to_string(klasor().join("kayitlar.json"))
            .ok()
            .and_then(|m| serde_json::from_str(&m).ok())
            .unwrap_or_default()
    }

    fn tablo_yaz(t: &BTreeMap<String, String>) -> bool {
        let Ok(m) = serde_json::to_vec(t) else { return false };
        gizli_yaz(&klasor().join("kayitlar.json"), &m)
    }

    pub fn yaz(ad: &str, deger: &str) -> Result<(), String> {
        let _k = KILIT.lock().unwrap_or_else(|e| e.into_inner());
        let sifre = anahtar(true).ok_or("Şifreli dosya hazırlanamadı.")?;
        let nonce = Aes256Gcm::generate_nonce(&mut OsRng);
        let sifreli = sifre.encrypt(&nonce, deger.as_bytes()).map_err(|_| "Şifrelenemedi.")?;
        let mut veri = nonce.to_vec();
        veri.extend_from_slice(&sifreli);
        let mut t = tablo();
        t.insert(ad.to_string(), B64.encode(veri));
        if tablo_yaz(&t) {
            Ok(())
        } else {
            Err("Şifreli dosyaya yazılamadı.".into())
        }
    }

    pub fn oku(ad: &str) -> Option<String> {
        let _k = KILIT.lock().unwrap_or_else(|e| e.into_inner());
        let veri = B64.decode(tablo().get(ad)?).ok()?;
        if veri.len() < 13 {
            return None;
        }
        let (n, c) = veri.split_at(12);
        let acik = anahtar(false)?.decrypt(Nonce::from_slice(n), c).ok()?;
        String::from_utf8(acik).ok()
    }

    /// Kayıt vardıysa siler ve true döner
    pub fn sil(ad: &str) -> bool {
        let _k = KILIT.lock().unwrap_or_else(|e| e.into_inner());
        let mut t = tablo();
        if t.remove(ad).is_none() {
            return false;
        }
        tablo_yaz(&t);
        true
    }
}
