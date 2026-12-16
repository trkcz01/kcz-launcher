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

fn kasa(sunucu: &str, oyuncu: &str) -> Sonuc<crate::kasa::Entry> {
    crate::kasa::Entry::new(KASA_SERVIS, &format!("sunucu-sifre:{}", anahtar(sunucu, oyuncu)))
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
    if s.is_empty() || s.len() > 253 || oyuncu.trim().is_empty() || oyuncu.trim().len() > 32 || sifre.is_empty() || sifre.len() > 200 {
        return Err("Geçersiz şifre bilgisi.".into());
    }
    if sifre.chars().any(char::is_whitespace) {
        return Err("Şifrede boşluk olamaz.".into());
    }
    kasa(&s, oyuncu)?.set_password(sifre).map_err(|e| format!("Şifre saklanamadı: {e}"))?;
    let a = anahtar(&s, oyuncu);
    let mut l = liste_oku();
    l.retain(|x| anahtar(&metin(x, "sunucu"), &metin(x, "oyuncu")) != a);
    // Yeni şifre kaydedilince "tutmadı" işareti kalkar
    l.push(json!({ "sunucu": s, "oyuncu": oyuncu.trim(), "zaman": chrono::Utc::now().timestamp_millis() }));
    liste_yaz(&l);
    log(format!("Sunucu şifresi hatırlandı: {s} ({})", oyuncu.trim()));
    Ok(())
}

pub fn getir(sunucu: &str, oyuncu: &str) -> Option<String> {
    kasa(sunucu, oyuncu).ok()?.get_password().ok().filter(|s| !s.is_empty())
}

/// Oyun "kayıtlı şifre tutmadı" dedi: listede işaretle (yeni şifre kaydedilince kalkar)
pub fn yanlis_isaretle(sunucu: &str, oyuncu: &str) {
    let a = anahtar(sunucu, oyuncu);
    let mut l = liste_oku();
    let mut degisti = false;
    for x in l.iter_mut() {
        if anahtar(&metin(x, "sunucu"), &metin(x, "oyuncu")) == a {
            x["yanlis"] = json!(true);
            degisti = true;
        }
    }
    if degisti {
        liste_yaz(&l);
        log(format!("Kayıtlı sunucu şifresi tutmadı: {} ({})", adres_sade(sunucu), oyuncu.trim()));
    }
}

/// Sunucu adresi bir IP ise: alan adıyla kaydedilmiş (ve bu IP'ye çıkan) aynı oyuncunun şifresi.
/// Ör. şifre launcher'dan "play.oxesnetwork.com" diye eklendi, oyun 95.70.222.124 ile girdi.
fn alan_adindan(sunucu: &str, oyuncu: &str) -> Option<String> {
    use std::net::ToSocketAddrs;
    let ip: std::net::IpAddr = adres_sade(sunucu).split(':').next()?.parse().ok()?;
    let ad = oyuncu.trim().to_lowercase();
    for x in liste_oku() {
        let s = metin(&x, "sunucu");
        if metin(&x, "oyuncu").trim().to_lowercase() != ad || s.parse::<std::net::IpAddr>().is_ok() {
            continue;
        }
        let hedef = if s.contains(':') { s.clone() } else { format!("{s}:25565") };
        let ayni = hedef.to_socket_addrs().map(|mut l| l.any(|a| a.ip() == ip)).unwrap_or(false);
        if ayni {
            if let Some(p) = getir(&s, oyuncu) {
                return Some(p);
            }
        }
    }
    None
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
    let Some(sifre) = getir(sunucu, oyuncu).or_else(|| alan_adindan(sunucu, oyuncu)) else { return false };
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

/// Launcher'dan elle ekle / değiştir (oyuna girmeden; ilk girişte de otomatik yazılır)
#[tauri::command]
pub fn sifre_ekle(sunucu: String, oyuncu: String, sifre: String) -> Sonuc<()> {
    // "play.oxesnetwork.com:25565" ya da "mc.ornek.com" gibi; boşluk ve şema olmasın
    let s = adres_sade(sunucu.trim().trim_start_matches("http://").trim_start_matches("https://").trim_end_matches('/'));
    if s.is_empty() || s.chars().any(|c| c.is_whitespace() || c == '/' || c == '|') {
        return Err("Sunucu adresini kontrol et (ör. play.oxesnetwork.com).".into());
    }
    let o = oyuncu.trim();
    if o.is_empty() || !o.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return Err("Oyuncu adı sadece harf, rakam ve _ olabilir.".into());
    }
    kaydet(&s, o, &sifre)
}

/// Kayıtlı şifreyi göster (Ayarlar'daki göz düğmesi)
#[tauri::command]
pub fn sifre_goster(sunucu: String, oyuncu: String) -> Option<String> {
    getir(&sunucu, &oyuncu)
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
