// Skin işlemleri: hesaptaki skinler, Minecraft Launcher'ın skin kütüphanesi, oyuncu adından skin,
// bilgisayardan skin ekleme ve skini Mojang'ın resmi API'siyle hesaba giydirme.
use crate::ayarlar::{self, Skin};
use crate::ortak::*;
use base64::Engine;
use serde_json::{json, Value};
use std::path::PathBuf;

fn b64(v: &[u8]) -> String {
    base64::engine::general_purpose::STANDARD.encode(v)
}

fn https(u: &str) -> String {
    u.replacen("http://", "https://", 1)
}

fn klasor() -> PathBuf {
    let k = kullanici_klasoru().join("skinler");
    let _ = std::fs::create_dir_all(&k);
    k
}

/// PNG skin dosyası mı (64x64 ya da eski 64x32)
fn png_kontrol(v: &[u8]) -> Sonuc<()> {
    if v.len() < 24 || v[..4] != [0x89, 0x50, 0x4e, 0x47] {
        return Err("Skin bir PNG dosyası olmalı.".into());
    }
    let g = u32::from_be_bytes(v[16..20].try_into().unwrap());
    let y = u32::from_be_bytes(v[20..24].try_into().unwrap());
    if g != 64 || (y != 64 && y != 32) {
        return Err("Skin 64x64 (ya da eski 64x32) boyutunda olmalı.".into());
    }
    if v.len() > 1024 * 1024 {
        return Err("Dosya çok büyük.".into());
    }
    Ok(())
}

/* ---------- Minecraft profili (önbellekli) ----------
Mojang bu adrese sık istek atılınca 429 "çok fazla istek" döndürüyor. Profil 2 dakika saklanır;
skin/pelerin değişince silinir. 429 gelirse eldeki son profil kullanılır. */
static PROFIL: std::sync::LazyLock<std::sync::Mutex<Option<(std::time::Instant, Value)>>> =
    std::sync::LazyLock::new(|| std::sync::Mutex::new(None));

pub fn profili_unut() {
    *PROFIL.lock().unwrap() = None;
}

async fn profil(erisim: &str) -> Sonuc<Value> {
    if let Some((z, p)) = PROFIL.lock().unwrap().clone() {
        if z.elapsed() < std::time::Duration::from_secs(120) {
            return Ok(p);
        }
    }
    match json_al_bos("https://api.minecraftservices.com/minecraft/profile", Some(erisim)).await {
        Ok(Some(p)) => {
            *PROFIL.lock().unwrap() = Some((std::time::Instant::now(), p.clone()));
            Ok(p)
        }
        Ok(None) => Err("Minecraft profili bulunamadı.".into()),
        Err(e) => {
            if let Some((_, p)) = PROFIL.lock().unwrap().clone() {
                return Ok(p);
            }
            Err(if e.contains("429") {
                "Mojang şu an çok fazla istek aldı. Bir dakika sonra tekrar dene.".into()
            } else {
                e
            })
        }
    }
}

/* ---------- Hesaptaki skinler ---------- */
pub async fn hesap_skinleri(erisim: &str) -> Option<(String, Vec<(String, bool, bool)>, Option<String>)> {
    let p = profil(erisim).await.ok()?;
    let mut s: Vec<(String, bool, bool)> = p["skins"]
        .as_array()
        .cloned()
        .unwrap_or_default()
        .iter()
        .map(|x| {
            (
                https(&metin(x, "url")),
                metin(x, "variant").eq_ignore_ascii_case("slim"),
                metin(x, "state") == "ACTIVE",
            )
        })
        .collect();
    s.sort_by_key(|x| !x.2);
    // Takılı pelerin (vitrinde karakterin sırtında gösterilir)
    let pelerin = p["capes"]
        .as_array()
        .and_then(|c| c.iter().find(|x| metin(x, "state") == "ACTIVE"))
        .map(|x| https(&metin(x, "url")))
        .filter(|u| !u.is_empty());
    Some((metin(&p, "name"), s, pelerin))
}

/// Oturum yenilenemese bile hesabın şu anki skini Mojang'ın herkese açık profilinden alınır
async fn acik_profil_skini(uuid: &str) -> Option<(String, bool, Option<String>)> {
    let id = uuid.replace('-', "");
    let p = json_al_bos(&format!("https://sessionserver.mojang.com/session/minecraft/profile/{id}"), None)
        .await
        .ok()??;
    let doku = p["properties"]
        .as_array()
        .and_then(|d| d.iter().find(|x| metin(x, "name") == "textures"))
        .map(|x| metin(x, "value"))?;
    let t: Value = serde_json::from_slice(&base64::engine::general_purpose::STANDARD.decode(doku).ok()?).ok()?;
    let url = https(&metin(&t["textures"]["SKIN"], "url"));
    if url.is_empty() {
        return None;
    }
    let ince = metin(&t["textures"]["SKIN"]["metadata"], "model") == "slim";
    let pelerin = Some(https(&metin(&t["textures"]["CAPE"], "url"))).filter(|u| !u.is_empty());
    Some((url, ince, pelerin))
}

/// "Hesabımdaki skini çek": önbellekleri boşaltır, skini yeniden alır ve ne olduğunu söyler
pub async fn yenile() -> Value {
    profili_unut();
    let Some((ad, uuid)) = crate::hesap::mevcut() else {
        return json!({ "ok": false, "hata": "Önce Microsoft hesabınla giriş yap." });
    };
    if crate::hesap::cevrimdisi_mi() {
        return json!({ "ok": true, "mesaj": format!(
            "{ad} isimle eklenmiş bir hesap: skini Dolap'tan seçip Giy'e bas. Seçmezsen aynı isimdeki Minecraft oyuncusunun skini kullanılır."
        ) });
    }
    KAFALAR.lock().unwrap().remove(&uuid.replace('-', "").to_lowercase());
    if let Some(o) = crate::hesap::yetki().await {
        if let Some((_, s, _)) = hesap_skinleri(&o.erisim).await {
            if s.iter().any(|x| x.2) {
                return json!({ "ok": true, "mesaj": format!("{ad} hesabının skini Microsoft'tan alındı.") });
            }
            return json!({ "ok": true, "mesaj": "Hesabında özel bir skin yok, Minecraft varsayılan skini (Steve/Alex) kullanıyor." });
        }
    }
    match acik_profil_skini(&uuid).await {
        Some(_) => json!({ "ok": true, "mesaj": format!("{ad} hesabının skini alındı (oturum yenilenemediği için herkese açık profilden).") }),
        None => json!({ "ok": false, "hata": "Skin alınamadı: hesabında özel skin yok ya da Mojang'a ulaşılamadı. Biraz sonra tekrar dene." }),
    }
}

/* ---------- Minecraft Launcher kütüphanesi ---------- */
pub struct KutuphaneSkini {
    pub id: String,
    pub ad: String,
    pub ince: bool,
    pub doku: String,
    pub tarih: i64,
    pub veri: Vec<u8>,
}

pub fn kutuphane() -> Vec<KutuphaneSkini> {
    // Linux'ta resmi launcher Flatpak ile kurulduysa dosyalar ~/.var/app/... altında durur
    let mut kokler = vec![resmi_minecraft_klasoru()];
    if cfg!(target_os = "linux") {
        let ev = PathBuf::from(std::env::var("HOME").unwrap_or_default());
        kokler.push(ev.join(".var/app/com.mojang.Minecraft/.minecraft"));
        kokler.push(ev.join(".var/app/com.mojang.Minecraft/data/minecraft"));
    }
    let mut sonuc: Vec<KutuphaneSkini> = vec![];
    let dosyalar: Vec<PathBuf> = kokler
        .iter()
        .flat_map(|k| ["launcher_custom_skins.json", "launcher_skins.json"].map(|d| k.join(d)))
        .collect();
    for yol in dosyalar {
        let Ok(m) = std::fs::read_to_string(&yol) else { continue };
        let Ok(j) = serde_json::from_str::<Value>(&m) else { continue };
        let kayitlar = j.get("customSkins").or_else(|| j.get("skins")).cloned().unwrap_or(j.clone());
        let Some(o) = kayitlar.as_object() else { continue };
        for k in o.values() {
            let resim = k
                .get("skinImage")
                .or_else(|| k.get("textureImage"))
                .and_then(|x| x.as_str())
                .unwrap_or("");
            let Some(b) = resim.strip_prefix("data:image/png;base64,") else {
                continue;
            };
            let Ok(veri) = base64::engine::general_purpose::STANDARD.decode(b) else {
                continue;
            };
            if png_kontrol(&veri).is_err() {
                continue;
            }
            let anahtar = sha1_hex(&veri);
            let ad: String = metin(k, "name").trim().chars().take(24).collect();
            if let Some(ayni) = sonuc.iter_mut().find(|x| x.id == anahtar[..16]) {
                if ayni.ad.is_empty() && !ad.is_empty() {
                    ayni.ad = ad;
                }
                continue;
            }
            let tarih = ["updated", "created"]
                .iter()
                .filter_map(|a| k.get(*a).and_then(|x| x.as_str()))
                .filter_map(|t| chrono::DateTime::parse_from_rfc3339(t).ok())
                .map(|t| t.timestamp_millis())
                .next()
                .unwrap_or(0);
            sonuc.push(KutuphaneSkini {
                id: anahtar[..16].to_string(),
                ad,
                ince: k.get("slim").and_then(|x| x.as_bool()).unwrap_or(false) || metin(k, "model") == "slim",
                doku: metin(k, "textureId"),
                tarih,
                veri,
            });
        }
    }
    sonuc.sort_by(|a, b| b.tarih.cmp(&a.tarih));
    sonuc
}

/* ---------- Vitrin listesi ---------- */
pub async fn liste() -> Value {
    let a = ayarlar::getir();
    let mut liste: Vec<Value> = vec![];
    let mut urller: Vec<String> = vec![];
    let yetki = crate::hesap::yetki().await;
    if yetki.is_none() {
        log("Skinler: hesap oturumu yok (giriş yenilenemedi), hesabın skini alınamadı.");
    }
    // İsimle hesap: Mojang'da hesabı yok; oyunda giyeceği skin (Dolap seçimi ya da aynı isimli oyuncunun)
    let yetki = match yetki {
        Some(o) if o.erisim.is_empty() => {
            if let Some((v, ince, kaynak)) = cevrimdisi_skini(&o.ad).await {
                if let Some(u) = kaynak.get("url").and_then(|x| x.as_str()) {
                    urller.push(u.to_string());
                }
                liste.push(json!({ "tur": "benim", "ad": "Senin skinin", "alt": format!("{} · isimle hesap (oyunda sen görürsün)", o.ad),
                    "doku": format!("data:image/png;base64,{}", b64(&v)), "ince": ince, "kaynak": kaynak }));
            }
            None
        }
        y => y,
    };
    if let Some(o) = yetki {
        let hs = hesap_skinleri(&o.erisim).await;
        if hs.is_none() {
            log("Skinler: Mojang profili alınamadı.");
        }
        if let Some((ad, skinler, pelerin)) = hs.clone() {
            for (i, (url, ince, aktif)) in skinler.iter().enumerate() {
                urller.push(url.clone());
                let kaynak = json!({ "url": url, "ince": ince });
                let anahtar = format!("u:{url}");
                if !*aktif && a.gizli_skinler.contains(&anahtar) {
                    continue;
                }
                liste.push(if *aktif {
                    json!({ "tur": "benim", "ad": "Senin skinin", "alt": ad, "doku": url, "ince": ince, "kaynak": kaynak, "pelerin": pelerin })
                } else {
                    json!({ "tur": "hesap", "ad": format!("Hesabındaki skin {i}"), "alt": "Minecraft hesabında", "doku": url, "ince": ince, "kaynak": kaynak, "anahtar": anahtar })
                });
            }
        }
    }
    // Oturum yenilenemediyse (ör. Linux'ta anahtar kasası yoksa) skini herkese açık profilden al
    if urller.is_empty() && !crate::hesap::cevrimdisi_mi() {
        if let Some((ad, uuid)) = crate::hesap::mevcut() {
            if let Some((url, ince, pelerin)) = acik_profil_skini(&uuid).await {
                urller.push(url.clone());
                liste.insert(0, json!({ "tur": "benim", "ad": "Senin skinin", "alt": ad, "doku": url, "ince": ince,
                    "kaynak": { "url": url, "ince": ince }, "pelerin": pelerin }));
            }
        }
    }
    let hashler: Vec<String> = urller.iter().filter_map(|u| u.rsplit('/').next().map(String::from)).collect();
    let mut n = 0;
    for k in kutuphane() {
        if !k.doku.is_empty() && hashler.contains(&k.doku) {
            continue; // şu an giydiğin skin zaten başta
        }
        let anahtar = format!("k:{}", k.id);
        if a.gizli_skinler.contains(&anahtar) {
            continue;
        }
        n += 1;
        let tarih = if k.tarih > 0 {
            chrono::DateTime::from_timestamp_millis(k.tarih)
                .map(|t| t.format("%d.%m.%Y").to_string())
                .unwrap_or_default()
        } else {
            String::new()
        };
        liste.push(json!({
            "tur": "kutuphane",
            "ad": if k.ad.is_empty() { format!("Skinim {n}") } else { k.ad.clone() },
            "alt": if tarih.is_empty() { "Minecraft Launcher kütüphanen".to_string() } else { format!("Minecraft Launcher kütüphanen · {tarih}") },
            "doku": format!("data:image/png;base64,{}", b64(&k.veri)),
            "ince": k.ince,
            "kaynak": { "kutuphane": k.id, "ince": k.ince },
            "anahtar": anahtar
        }));
    }
    for (i, s) in a.skinler.iter().enumerate() {
        if let Some(u) = &s.url {
            if urller.contains(u) {
                continue;
            }
        }
        let doku = if let Some(u) = &s.url {
            Some(https(u))
        } else if let Some(d) = &s.dosya {
            std::fs::read(klasor().join(d))
                .ok()
                .map(|v| format!("data:image/png;base64,{}", b64(&v)))
        } else {
            None
        };
        if let Some(doku) = doku {
            liste.push(json!({
                "tur": "ekli", "sira": i, "ad": s.ad, "alt": if s.url.is_some() { "Oyuncu skini" } else { "Senin dosyan" },
                "doku": doku, "ince": s.ince, "kaynak": s
            }));
        }
    }
    Value::Array(liste)
}

/* ---------- Oyuncu adından skin ---------- */
pub async fn isimden_ekle(isim: &str) -> Sonuc<()> {
    let isim = isim.trim();
    if !(2..=16).contains(&isim.len()) || !isim.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return Err("Geçerli bir Minecraft kullanıcı adı yaz.".into());
    }
    let o = json_al_bos(&format!("https://api.mojang.com/users/profiles/minecraft/{isim}"), None)
        .await?
        .ok_or("Bu isimde bir oyuncu bulunamadı.")?;
    let id = metin(&o, "id");
    let p = json_al_bos(&format!("https://sessionserver.mojang.com/session/minecraft/profile/{id}"), None)
        .await?
        .ok_or("Bu oyuncunun skini alınamadı.")?;
    let doku = p["properties"]
        .as_array()
        .and_then(|d| d.iter().find(|x| metin(x, "name") == "textures"))
        .map(|x| metin(x, "value"))
        .ok_or("Bu oyuncunun skini alınamadı.")?;
    let t: Value = serde_json::from_slice(&base64::engine::general_purpose::STANDARD.decode(doku).h()?).h()?;
    let s = &t["textures"]["SKIN"];
    let url = https(&metin(s, "url"));
    if url.is_empty() {
        return Err("Bu oyuncu varsayılan skini kullanıyor.".into());
    }
    let ince = metin(&s["metadata"], "model") == "slim";
    let mut a = ayarlar::getir();
    if !a.skinler.iter().any(|x| x.url.as_deref() == Some(&url)) {
        a.skinler.push(Skin {
            ad: metin(&o, "name"),
            url: Some(url),
            dosya: None,
            ince,
        });
    }
    ayarlar::kaydet(&json!({ "skinler": a.skinler }));
    Ok(())
}

/* ---------- Oyuncu kafası (arkadaş listesi, hesaplar) ----------
   Dış site (mc-heads) bazen Steve gösteriyordu: skin doğrudan Mojang'dan alınır, 15 dk saklanır. */
static KAFALAR: std::sync::LazyLock<std::sync::Mutex<std::collections::HashMap<String, (u64, Option<String>)>>> =
    std::sync::LazyLock::new(Default::default);

pub async fn kafa_dokusu(kimlik: &str) -> Option<String> {
    let k = kimlik.trim().replace('-', "").to_lowercase();
    if k.is_empty() || k.len() > 32 || !k.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
        return None;
    }
    let simdi = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    if let Some((z, v)) = KAFALAR.lock().unwrap().get(&k) {
        if simdi.saturating_sub(*z) < 15 * 60 {
            return v.clone();
        }
    }
    let sonuc = async {
        // 32 karakter: UUID; değilse oyuncu adı
        let id = if k.len() == 32 && k.chars().all(|c| c.is_ascii_hexdigit()) {
            k.clone()
        } else {
            let o = json_al_bos(&format!("https://api.mojang.com/users/profiles/minecraft/{k}"), None).await.ok()??;
            metin(&o, "id")
        };
        let p = json_al_bos(&format!("https://sessionserver.mojang.com/session/minecraft/profile/{id}"), None)
            .await
            .ok()??;
        let doku = p["properties"]
            .as_array()
            .and_then(|d| d.iter().find(|x| metin(x, "name") == "textures"))
            .map(|x| metin(x, "value"))?;
        let t: Value = serde_json::from_slice(&base64::engine::general_purpose::STANDARD.decode(doku).ok()?).ok()?;
        let url = https(&metin(&t["textures"]["SKIN"], "url"));
        if !url.starts_with("https://textures.minecraft.net/") {
            return None;
        }
        let v = ISTEMCI.get(&url).send().await.ok()?.bytes().await.ok()?;
        Some(format!("data:image/png;base64,{}", b64(&v)))
    }
    .await;
    if sonuc.is_none() {
        log(format!("Kafa resmi alınamadı: {k}"));
    }
    KAFALAR.lock().unwrap().insert(k, (simdi, sonuc.clone()));
    sonuc
}

/* ---------- Bilgisayardan skin ---------- */
pub fn dosyadan_ekle(kaynak: &std::path::Path, ince: bool) -> Sonuc<()> {
    let veri = std::fs::read(kaynak).h()?;
    png_kontrol(&veri)?;
    let ad = format!("{}.png", &sha1_hex(&veri)[..16]);
    std::fs::write(klasor().join(&ad), &veri).h()?;
    let gorunen: String = kaynak
        .file_stem()
        .map(|x| x.to_string_lossy().to_string())
        .unwrap_or_default()
        .chars()
        .take(24)
        .collect();
    let mut a = ayarlar::getir();
    if !a.skinler.iter().any(|x| x.dosya.as_deref() == Some(&ad)) {
        a.skinler.push(Skin {
            ad: gorunen,
            url: None,
            dosya: Some(ad),
            ince,
        });
    }
    ayarlar::kaydet(&json!({ "skinler": a.skinler }));
    Ok(())
}

pub fn kaldir(sira: usize) {
    let mut a = ayarlar::getir();
    if sira < a.skinler.len() {
        a.skinler.remove(sira);
    }
    ayarlar::kaydet(&json!({ "skinler": a.skinler }));
}

/// Vitrindeki bir skinin dosyası: bilgisayardan eklenen ya da Minecraft Launcher kütüphanesindeki.
/// None: adresle (textures.minecraft.net) duran skin.
fn kaynak_dosyasi(kaynak: &Value) -> Sonuc<Option<Vec<u8>>> {
    if kaynak.get("hazir").is_some() {
        return Err("Bu hazır skin artık launcher'da yok.".into());
    }
    if let Some(d) = kaynak.get("dosya").and_then(|x| x.as_str()) {
        let ad = std::path::Path::new(d)
            .file_name()
            .map(|x| x.to_string_lossy().to_string())
            .unwrap_or_default();
        return Ok(Some(std::fs::read(klasor().join(ad)).map_err(|_| "Skin dosyası bulunamadı.".to_string())?));
    }
    if let Some(k) = kaynak.get("kutuphane").and_then(|x| x.as_str()) {
        return Ok(Some(
            kutuphane()
                .into_iter()
                .find(|x| x.id == k)
                .map(|x| x.veri)
                .ok_or("Bu skin artık Minecraft Launcher kütüphanesinde yok.")?,
        ));
    }
    Ok(None)
}

/// Skinin PNG'si (adresle duransa indirilir; sadece textures.minecraft.net)
async fn kaynak_png(kaynak: &Value) -> Sonuc<Vec<u8>> {
    if let Some(v) = kaynak_dosyasi(kaynak)? {
        return Ok(v);
    }
    let url = https(kaynak.get("url").and_then(|x| x.as_str()).unwrap_or(""));
    if !url.starts_with("https://textures.minecraft.net/") {
        return Err("Bu skin giyilemiyor.".into());
    }
    let r = ISTEMCI.get(&url).send().await.map_err(|_| "İnternete bağlanılamadı.".to_string())?;
    if !r.status().is_success() {
        return Err(format!("Skin indirilemedi ({}).", r.status().as_u16()));
    }
    Ok(r.bytes().await.h()?.to_vec())
}

/* ---------- İsimle (çevrimdışı) hesabın skini ----------
Mojang'a skin takılamaz (hesap yok). Dolap'ta "Giy" seçimi burada saklanır; oyun açılırken KCZ Client'a
config/kcz-skin-<ad>.json + .png olarak verilir (YerelSkin.java). Seçim yoksa aynı isimdeki Minecraft
oyuncusunun skini. Son bulunan skin saklanır: internet yokken de görünür. */
fn cevrimdisi_klasoru() -> PathBuf {
    let k = klasor().join("cevrimdisi");
    let _ = std::fs::create_dir_all(&k);
    k
}

fn cevrimdisi_anahtar(ad: &str) -> String {
    ad.chars().filter(|c| c.is_ascii_alphanumeric() || *c == '_').take(16).collect::<String>().to_lowercase()
}

fn secimler() -> serde_json::Map<String, Value> {
    std::fs::read_to_string(cevrimdisi_klasoru().join("secimler.json"))
        .ok()
        .and_then(|m| serde_json::from_str::<Value>(&m).ok())
        .and_then(|v| v.as_object().cloned())
        .unwrap_or_default()
}

/// Dolap'ta "Giy" (isimle hesap): seçim saklanır, oyun bir sonraki açılışta bu skinle başlar
fn cevrimdisi_giy(ad: &str, kaynak: &Value) -> Sonuc<()> {
    let anahtar = cevrimdisi_anahtar(ad);
    if anahtar.is_empty() {
        return Err("Hesap adı geçersiz.".into());
    }
    let mut temiz = serde_json::Map::new();
    for k in ["url", "dosya", "kutuphane"] {
        if let Some(v) = kaynak.get(k).and_then(|x| x.as_str()) {
            temiz.insert(k.into(), json!(v.chars().take(300).collect::<String>()));
        }
    }
    if temiz.is_empty() {
        return Err("Bu skin giyilemiyor.".into());
    }
    temiz.insert("ince".into(), json!(kaynak.get("ince").and_then(|x| x.as_bool()).unwrap_or(false)));
    // Dosya/kütüphane skini yerinde mi (adresle duran oyunda indirilir)
    kaynak_dosyasi(&Value::Object(temiz.clone()))?;
    let mut s = secimler();
    s.insert(anahtar, Value::Object(temiz));
    std::fs::write(cevrimdisi_klasoru().join("secimler.json"), Value::Object(s).to_string()).h()?;
    Ok(())
}

/// Aynı isimdeki Minecraft oyuncusunun skini: Ok(None) = böyle oyuncu yok ya da varsayılan skinli
async fn isim_skini(ad: &str) -> Sonuc<Option<(String, bool)>> {
    let a = cevrimdisi_anahtar(ad);
    let Some(o) = json_al_bos(&format!("https://api.mojang.com/users/profiles/minecraft/{a}"), None).await? else {
        return Ok(None);
    };
    let id = metin(&o, "id");
    let Some(p) = json_al_bos(&format!("https://sessionserver.mojang.com/session/minecraft/profile/{id}"), None).await? else {
        return Ok(None);
    };
    let Some(doku) = p["properties"]
        .as_array()
        .and_then(|d| d.iter().find(|x| metin(x, "name") == "textures"))
        .map(|x| metin(x, "value"))
    else {
        return Ok(None);
    };
    let t: Value = serde_json::from_slice(&base64::engine::general_purpose::STANDARD.decode(doku).h()?).h()?;
    let url = https(&metin(&t["textures"]["SKIN"], "url"));
    if !url.starts_with("https://textures.minecraft.net/") {
        return Ok(None);
    }
    Ok(Some((url, metin(&t["textures"]["SKIN"]["metadata"], "model") == "slim")))
}

/// İsimle hesabın skini (oyuna hazır 64x64 PNG, ince mi, kaynak). Önce Dolap seçimi, sonra aynı isimli
/// oyuncu; internete ulaşılamazsa son bulunan. None: varsayılan skin (Steve/Alex).
async fn cevrimdisi_skini(ad: &str) -> Option<(Vec<u8>, bool, Value)> {
    let anahtar = cevrimdisi_anahtar(ad);
    if anahtar.is_empty() {
        return None;
    }
    let (png, bilgi) = (cevrimdisi_klasoru().join(format!("{anahtar}.png")), cevrimdisi_klasoru().join(format!("{anahtar}.json")));
    let onbellek = || -> Option<(Vec<u8>, bool, Value)> {
        let v = std::fs::read(&png).ok()?;
        let b: Value = serde_json::from_str(&std::fs::read_to_string(&bilgi).ok()?).ok()?;
        Some((v, b["ince"].as_bool().unwrap_or(false), b["kaynak"].clone()))
    };
    let sure = std::time::Duration::from_secs(5);
    let bulunan: Sonuc<Option<(Vec<u8>, bool, Value)>> = if let Some(k) = secimler().get(&anahtar).cloned() {
        let ince = k["ince"].as_bool().unwrap_or(false);
        match tokio::time::timeout(sure, kaynak_png(&k)).await {
            Ok(Ok(v)) => Ok(Some((v, ince, k))),
            Ok(Err(e)) => Err(e),
            Err(_) => Err("zaman aşımı".into()),
        }
    } else {
        match tokio::time::timeout(sure, isim_skini(ad)).await {
            Ok(Ok(Some((url, ince)))) => {
                let k = json!({ "url": url, "ince": ince });
                match tokio::time::timeout(sure, kaynak_png(&k)).await {
                    Ok(Ok(v)) => Ok(Some((v, ince, k))),
                    Ok(Err(e)) => Err(e),
                    Err(_) => Err("zaman aşımı".into()),
                }
            }
            Ok(Ok(None)) => Ok(None),
            Ok(Err(e)) => Err(e),
            Err(_) => Err("zaman aşımı".into()),
        }
    };
    match bulunan {
        Ok(Some((v, ince, k))) => {
            let v = oyuna_hazirla(&v)?;
            let _ = std::fs::write(&png, &v);
            let _ = std::fs::write(&bilgi, json!({ "ince": ince, "kaynak": k }).to_string());
            Some((v, ince, k))
        }
        Ok(None) => {
            let _ = std::fs::remove_file(&png);
            let _ = std::fs::remove_file(&bilgi);
            None
        }
        Err(e) => {
            log(format!("İsimle hesap skini alınamadı ({ad}): {e}; son bulunan kullanılıyor."));
            onbellek()
        }
    }
}

/// Skini oyunun beklediği hale getirir (Minecraft'ın indirdiği skinlere yaptığı gibi): eski 64x32 skin
/// 64x64'e çevrilir, gövde katmanları opak yapılır. Bozuk/yanlış boyutsa None.
fn oyuna_hazirla(v: &[u8]) -> Option<Vec<u8>> {
    let kaynak = image::load_from_memory_with_format(v, image::ImageFormat::Png).ok()?.to_rgba8();
    let (g, y) = kaynak.dimensions();
    if g != 64 || (y != 64 && y != 32) {
        return None;
    }
    let eski = y == 32;
    let mut r = image::RgbaImage::new(64, 64);
    for yy in 0..y {
        for xx in 0..64 {
            r.put_pixel(xx, yy, *kaynak.get_pixel(xx, yy));
        }
    }
    // (x, y, dx, dy, en, boy, aynala): oyunun kendi dönüşümü
    let kopya = |r: &mut image::RgbaImage, x: i32, y: i32, dx: i32, dy: i32, en: i32, boy: i32, ayna: bool| {
        for j in 0..boy {
            for k in 0..en {
                let l = if ayna { en - 1 - k } else { k };
                let p = *r.get_pixel((x + k) as u32, (y + j) as u32);
                r.put_pixel((x + dx + l) as u32, (y + dy + j) as u32, p);
            }
        }
    };
    if eski {
        for (x, y, dx, dy, en, boy) in [
            (4, 16, 16, 32, 4, 4),
            (8, 16, 16, 32, 4, 4),
            (0, 20, 24, 32, 4, 12),
            (4, 20, 16, 32, 4, 12),
            (8, 20, 8, 32, 4, 12),
            (12, 20, 16, 32, 4, 12),
            (44, 16, -8, 32, 4, 4),
            (48, 16, -8, 32, 4, 4),
            (40, 20, 0, 32, 4, 12),
            (44, 20, -8, 32, 4, 12),
            (48, 20, -16, 32, 4, 12),
            (52, 20, -8, 32, 4, 12),
        ] {
            kopya(&mut r, x, y, dx, dy, en, boy, true);
        }
    }
    let opak = |r: &mut image::RgbaImage, x0: u32, y0: u32, x1: u32, y1: u32| {
        for xx in x0..x1 {
            for yy in y0..y1 {
                r.get_pixel_mut(xx, yy).0[3] = 255;
            }
        }
    };
    opak(&mut r, 0, 0, 32, 16);
    if eski {
        // Eski skinlerde şapka katmanı tamamen doluysa (saydamlık yoksa) gizlenir
        let dolu = (32..64).all(|xx| (0..32).all(|yy| r.get_pixel(xx, yy).0[3] >= 128));
        if dolu {
            for xx in 32..64 {
                for yy in 0..32 {
                    r.get_pixel_mut(xx, yy).0[3] = 0;
                }
            }
        }
    }
    opak(&mut r, 0, 16, 64, 32);
    opak(&mut r, 16, 48, 48, 64);
    let mut cikti = std::io::Cursor::new(Vec::new());
    r.write_to(&mut cikti, image::ImageFormat::Png).ok()?;
    Some(cikti.into_inner())
}

/// Oyun açılmadan önce (oyun.rs): isimle hesapsa KCZ Client'a skin dosyasını ver, değilse kaldır
pub async fn oyun_icin_yaz(oyun_dizini: &std::path::Path, ad: &str, cevrimdisi: bool) {
    let config = oyun_dizini.join("config");
    // Hesap adına göre dosya: aynı klasörden iki oyun (iki hesap) açılınca birbirinin skinini ezmesin.
    // Eski tek dosya (kcz-skin.json/png) artık kullanılmıyor.
    let _ = std::fs::remove_file(config.join("kcz-skin.json"));
    let _ = std::fs::remove_file(config.join("kcz-skin.png"));
    let kok = format!("kcz-skin-{}", ad.to_lowercase());
    let (j, p) = (config.join(format!("{kok}.json")), config.join(format!("{kok}.png")));
    let bulunan = if cevrimdisi { cevrimdisi_skini(ad).await } else { None };
    match bulunan {
        Some((v, ince, _)) => {
            let _ = std::fs::create_dir_all(&config);
            let tamam = std::fs::write(&p, &v).is_ok()
                && std::fs::write(&j, json!({ "ad": ad, "ince": ince }).to_string()).is_ok();
            if tamam {
                log(format!("İsimle hesap skini oyuna verildi ({ad}, {}).", if ince { "ince kol" } else { "normal kol" }));
            }
        }
        None => {
            let _ = std::fs::remove_file(&j);
            let _ = std::fs::remove_file(&p);
        }
    }
}

/* ---------- İsimle hesabın skini arkadaşlara ---------- */
/// (hesap, skin özeti) son gönderilen ve zamanı: aynıysa tekrar gönderilmez, en çok 10 dakikada bir bakılır
static PAYLASILAN: std::sync::LazyLock<std::sync::Mutex<(String, u64)>> = std::sync::LazyLock::new(|| std::sync::Mutex::new((String::new(), 0)));

/// İsimle (premium olmadan) girende Dolap'ta seçilen skin KCZ Core'a yüklenir: arkadaşları launcher'da görür.
/// Premium hesapta skin Mojang'dadır: Core'daki boşaltılır. `hemen`: skin az önce değişti, beklemeden bak.
pub async fn paylas(hemen: bool) {
    let simdi = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0);
    if !hemen && simdi.saturating_sub(PAYLASILAN.lock().unwrap().1) < 600 {
        return;
    }
    let Some((ad, uuid)) = crate::hesap::mevcut() else { return };
    if ad.is_empty() || uuid.len() < 13 {
        return;
    }
    // Sürüm 3 UUID = isimle hesap (Microsoft girişi olmayan)
    let isimle = uuid.replace('-', "").as_bytes().get(12) == Some(&b'3');
    let (png, ince) = if isimle {
        match cevrimdisi_skini(&ad).await {
            Some((v, ince, _)) if png_kontrol(&v).is_ok() && v.len() <= 24576 => (b64(&v), ince),
            _ => (String::new(), false),
        }
    } else {
        (String::new(), false)
    };
    let anahtar = format!("{}|{}|{}", ad.to_lowercase(), ince, sha1_hex(png.as_bytes()));
    if PAYLASILAN.lock().unwrap().0 == anahtar {
        PAYLASILAN.lock().unwrap().1 = simdi;
        return;
    }
    let r = crate::sunucu::sosyal("skin_kaydet".into(), Some(json!({ "p_png": png, "p_ince": ince }))).await;
    if r["ok"].as_bool() == Some(true) {
        *PAYLASILAN.lock().unwrap() = (anahtar, simdi);
        if !png.is_empty() {
            log(format!("İsimle hesap skini arkadaşlarla paylaşıldı ({ad})."));
        }
    } else {
        log(format!("Skin paylaşılamadı: {}", r["hata"].as_str().unwrap_or("?")));
        PAYLASILAN.lock().unwrap().1 = simdi;
    }
}

/* ---------- Skini hesaba giydir ---------- */
/// Dönen true: isimle hesap (skin Mojang'a değil, bu bilgisayarda oyuna takıldı)
pub async fn giy(kaynak: &Value) -> Sonuc<bool> {
    let o = crate::hesap::yetki().await.ok_or("Önce Microsoft hesabınla giriş yapmalısın.")?;
    if o.erisim.is_empty() {
        cevrimdisi_giy(&o.ad, kaynak)?;
        return Ok(true);
    }
    let ince = kaynak.get("ince").and_then(|x| x.as_bool()).unwrap_or(false);
    let variant = if ince { "slim" } else { "classic" };
    let adres = "https://api.minecraftservices.com/minecraft/profile/skins";

    // Gönderilecek dosya (varsa)
    let veri = kaynak_dosyasi(kaynak)?;

    let r = if let Some(v) = veri {
        png_kontrol(&v)?;
        let parca = reqwest::multipart::Part::bytes(v).file_name("skin.png").mime_str("image/png").h()?;
        let form = reqwest::multipart::Form::new().text("variant", variant).part("file", parca);
        ISTEMCI.post(adres).bearer_auth(&o.erisim).multipart(form).send().await.h()?
    } else {
        let url = https(kaynak.get("url").and_then(|x| x.as_str()).unwrap_or(""));
        if !url.starts_with("https://textures.minecraft.net/") {
            return Err("Bu skin giyilemiyor.".into());
        }
        ISTEMCI
            .post(adres)
            .bearer_auth(&o.erisim)
            .json(&json!({ "variant": variant, "url": url }))
            .send()
            .await
            .h()?
    };
    match r.status().as_u16() {
        200..=299 => {
            profili_unut();
            Ok(false)
        }
        429 => Err("Çok sık skin değiştirdin, biraz bekleyip tekrar dene.".into()),
        k => Err(format!("Skin değiştirilemedi ({k}).")),
    }
}

/* ---------- Pelerinler (Mojang hesabındaki resmi pelerinler) ---------- */
pub async fn pelerinler() -> Sonuc<Value> {
    let o = crate::hesap::yetki().await.ok_or("Önce Microsoft hesabınla giriş yapmalısın.")?;
    let p = profil(&o.erisim).await?;
    let liste: Vec<Value> = p["capes"]
        .as_array()
        .cloned()
        .unwrap_or_default()
        .iter()
        .map(|c| {
            json!({
                "id": metin(c, "id"),
                "ad": metin(c, "alias"),
                "doku": https(&metin(c, "url")),
                "aktif": metin(c, "state") == "ACTIVE",
            })
        })
        .collect();
    Ok(Value::Array(liste))
}

/// id boşsa pelerin çıkarılır
pub async fn pelerin_tak(id: &str) -> Sonuc<()> {
    let o = crate::hesap::yetki().await.ok_or("Önce Microsoft hesabınla giriş yapmalısın.")?;
    let adres = "https://api.minecraftservices.com/minecraft/profile/capes/active";
    let r = if id.is_empty() {
        ISTEMCI.delete(adres).bearer_auth(&o.erisim).send().await.h()?
    } else {
        ISTEMCI.put(adres).bearer_auth(&o.erisim).json(&json!({ "capeId": id })).send().await.h()?
    };
    match r.status().as_u16() {
        200..=299 => {
            profili_unut();
            Ok(())
        }
        429 => Err("Çok sık değiştirdin, biraz bekleyip tekrar dene.".into()),
        k => Err(format!("Pelerin değiştirilemedi ({k}).")),
    }
}

/// Hesap geçmişindeki, Minecraft Launcher kütüphanesindeki ya da hazır bir skini vitrinden kaldırır
/// (asıl dosyalara dokunulmaz; "gizlenenleri geri getir" ile döner)
pub fn gizle(anahtar: &str) {
    let mut a = ayarlar::getir();
    if !anahtar.is_empty() && !a.gizli_skinler.iter().any(|x| x == anahtar) {
        a.gizli_skinler.push(anahtar.to_string());
    }
    ayarlar::kaydet(&json!({ "gizliSkinler": a.gizli_skinler }));
}

pub fn gizlenenleri_geri() {
    ayarlar::kaydet(&json!({ "gizliSkinler": [] }));
}
