// Sunucu şifreleri (AuthMe gibi /login isteyen sunucular).
// KCZ Client oyunda /login, /register ya da /changepassword ile girilen şifreyi gönderir; burada
// sunucu adresi + oyuncu adına göre Windows Kimlik Bilgisi Yöneticisi'nde (Linux'ta Secret Service) saklanır.
// Aynı sunucuya aynı adla girince oyun ister, şifre tek seferlik config/kcz-sifre.json ile gider
// (oyun okuyunca siler; okunmazsa köprü 15 sn sonra siler). Şifreler hiçbir zaman düz dosyada durmaz:
// sunucu-sifreleri.json'da sadece hangi sunucu/oyuncu için kayıt olduğu (şifresiz) tutulur.
use crate::ortak::*;
use serde_json::{json, Value};

const KASA_SERVIS: &str = "KÇZ Launcher";

/// "Play.OxesNetwork.com:25565" ile "play.oxesnetwork.com" aynı sayılsın (oyundaki Sifreler.adresSade ile aynı)
pub fn adres_sade(s: &str) -> String {
    let mut a = s.trim().to_lowercase();
    if let Some(b) = a.strip_suffix(":25565") {
        a = b.to_string();
    }
    while a.ends_with('.') {
        a.pop();
    }
    a
}

fn anahtar(sunucu: &str, oyuncu: &str) -> String {
    format!("{}|{}", adres_sade(sunucu), oyuncu.trim().to_lowercase())
}

fn kasa(sunucu: &str, oyuncu: &str) -> Sonuc<keyring::Entry> {
    keyring::Entry::new(KASA_SERVIS, &format!("sunucu-sifre:{}", anahtar(sunucu, oyuncu)))
        .map_err(|e| format!("Şifre kasası açılamadı: {e}"))
}

fn liste_dosyasi() -> std::path::PathBuf {
    kullanici_klasoru().join("sunucu-sifreleri.json")
}

fn liste_oku() -> Vec<Value> {
    std::fs::read_to_string(liste_dosyasi())
        .ok()
        .and_then(|m| serde_json::from_str(&m).ok())
        .unwrap_or_default()
}

fn liste_yaz(l: &[Value]) {
    if let Ok(m) = serde_json::to_string_pretty(l) {
        let _ = std::fs::write(liste_dosyasi(), m);
    }
}

pub fn kaydet(sunucu: &str, oyuncu: &str, sifre: &str) -> Sonuc<()> {
    let s = adres_sade(sunucu);
    if s.is_empty() || oyuncu.trim().is_empty() || sifre.is_empty() || sifre.len() > 200 {
        return Err("Geçersiz şifre bilgisi.".into());
    }
    kasa(&s, oyuncu)?.set_password(sifre).map_err(|e| format!("Şifre saklanamadı: {e}"))?;
    let a = anahtar(&s, oyuncu);
    let mut l = liste_oku();
    l.retain(|x| anahtar(&metin(x, "sunucu"), &metin(x, "oyuncu")) != a);
    l.push(json!({ "sunucu": s, "oyuncu": oyuncu.trim(), "zaman": chrono::Utc::now().timestamp_millis() }));
    liste_yaz(&l);
    log(format!("Sunucu şifresi hatırlandı: {s} ({})", oyuncu.trim()));
    Ok(())
}

pub fn getir(sunucu: &str, oyuncu: &str) -> Option<String> {
    kasa(sunucu, oyuncu).ok()?.get_password().ok().filter(|s| !s.is_empty())
}

fn sil(sunucu: &str, oyuncu: &str) {
    if let Ok(k) = kasa(sunucu, oyuncu) {
        let _ = k.delete_credential();
    }
    let a = anahtar(sunucu, oyuncu);
    let mut l = liste_oku();
    l.retain(|x| anahtar(&metin(x, "sunucu"), &metin(x, "oyuncu")) != a);
    liste_yaz(&l);
}

/// Oyunun istediği şifreyi tek seferlik dosyaya yazar (oyun okuyup siler)
pub fn oyuna_ver(config: &std::path::Path, sunucu: &str, oyuncu: &str) -> bool {
    if !crate::ayarlar::getir().istemci.sifre_hatirla {
        return false;
    }
    let Some(sifre) = getir(sunucu, oyuncu) else { return false };
    let veri = json!({ "sunucu": adres_sade(sunucu), "oyuncu": oyuncu, "sifre": sifre });
    let gecici = config.join("kcz-sifre.json.tmp");
    std::fs::write(&gecici, veri.to_string()).is_ok() && std::fs::rename(&gecici, config.join("kcz-sifre.json")).is_ok()
}

/* ---------- Arayüz ---------- */
#[tauri::command]
pub fn sifre_listesi() -> Value {
    let mut l = liste_oku();
    l.sort_by_key(|x| std::cmp::Reverse(x["zaman"].as_i64().unwrap_or(0)));
    json!(l)
}

#[tauri::command]
pub fn sifre_sil(sunucu: String, oyuncu: String) -> bool {
    sil(&sunucu, &oyuncu);
    true
}

#[tauri::command]
pub fn sifre_hepsini_sil() -> bool {
    for x in liste_oku() {
        sil(&metin(&x, "sunucu"), &metin(&x, "oyuncu"));
    }
    liste_yaz(&[]);
    true
}
