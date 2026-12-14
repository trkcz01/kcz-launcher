// Microsoft / Minecraft hesabı ile giriş.
//  1) "tarayici": Microsoft cihaz kodu. Sayfa Edge'de açılır, Windows hesabı zaten açık olduğu için
//     hesaba tıklayıp izin vermek yeter.
//  2) "pencere": Giriş, launcher'ın açtığı küçük bir pencerede yapılır.
// Giriş anahtarı Windows Kimlik Bilgisi Yöneticisi'nde saklanır (şifreli).
use crate::ortak::*;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, LazyLock, Mutex};
use std::time::{Duration, Instant, SystemTime};
use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder};

const LIVE: &str = "https://login.live.com";
const KAPSAM: &str = "service::user.auth.xboxlive.com::MBI_SSL";
// Cihaz kodu girişi için istemci kimliği
const CIHAZ_ISTEMCI: &str = "00000000441cc96b";
// Pencerede giriş için istemci kimliği ve dönüş adresi (resmi launcher'ın kullandığı)
const PENCERE_ISTEMCI: &str = "00000000402b5328";
const DONUS: &str = "https://login.live.com/oauth20_desktop.srf";

const KASA_SERVIS: &str = "KÇZ Launcher";
const KASA_HESAP: &str = "microsoft-hesabi";

#[derive(Serialize, Deserialize, Clone)]
struct Kayit {
    yontem: String,   // "tarayici" | "pencere"
    yenileme: String, // Microsoft yenileme anahtarı
}

#[derive(Clone)]
pub struct Oturum {
    pub ad: String,
    pub uuid: String,
    pub erisim: String,
    /// Minecraft anahtarının alındığı an. Duvar saati: bilgisayar uykudayken geçen süre de sayılsın
    /// (Instant Windows'ta uykuyu saymayabilir, süresi dolmuş anahtarla oyun açılırdı).
    zaman: SystemTime,
}

impl Oturum {
    fn yas(&self) -> Duration {
        self.zaman.elapsed().unwrap_or(Duration::ZERO)
    }
}

/// Minecraft erişim anahtarı 24 saat geçerli. Bundan yeniyse OYNA'da internete hiç sorulmaz.
/// (Eskiden 30 dakikaydı: launcher yarım saatten uzun açık kalınca her OYNA'da Microsoft → Xbox →
/// Minecraft zinciri baştan yapılıyordu; isteklerden biri takılınca oyun dakikalarca açılmıyordu.)
const TAZE_SURE: Duration = Duration::from_secs(20 * 3600);
/// Yenileme olmazsa eldeki anahtar bu yaşa kadar kullanılmaya devam eder (24 saatten önce pay bırakıldı)
const SON_KULLANIM: Duration = Duration::from_secs(23 * 3600 + 30 * 60);
/// Giriş isteklerinin her biri en fazla bu kadar bekler (ortak istemcinin süresi indirmeler için 10 dk)
const ISTEK_SINIRI: Duration = Duration::from_secs(20);
/// Microsoft → Xbox → Minecraft zincirinin tamamı en fazla bu kadar sürer
const ZINCIR_SINIRI: Duration = Duration::from_secs(60);

static OTURUM: LazyLock<Mutex<Option<Oturum>>> = LazyLock::new(|| Mutex::new(None));
static BEKLEYEN: AtomicU64 = AtomicU64::new(0);
/// Oyundaki hesap menüsünden başlatılan girişin sonucu (oyun köprüsü alır)
pub static OYUN_GIRIS: LazyLock<Mutex<Option<Value>>> = LazyLock::new(|| Mutex::new(None));

/* ---------- Anahtarı saklama ---------- */
fn kasa() -> Option<keyring::Entry> {
    keyring::Entry::new(KASA_SERVIS, KASA_HESAP).ok()
}

fn kaydet(k: &Kayit) {
    if let (Some(e), Ok(m)) = (kasa(), serde_json::to_string(k)) {
        if let Err(h) = e.set_password(&m) {
            log(format!("Giriş bilgisi saklanamadı (anahtar kasası): {h}"));
        }
    }
}

fn oku() -> Option<Kayit> {
    let m = kasa()?.get_password().ok()?;
    serde_json::from_str(&m).ok()
}

fn sil() {
    if let Some(e) = kasa() {
        let _ = e.delete_credential();
    }
}

/* ---------- Birden fazla hesap ----------
Aktif hesabın anahtarı yukarıdaki kasada durur (eskisi gibi). Her hesabın bir kopyası da
"hesap-<uuid>" adıyla ayrı saklanır (Windows bir kayıtta ~2,5 KB'tan fazlasına izin vermiyor).
Hesapların adları ve sırası şifresiz bir dosyada: hesaplar.json (anahtar içermez). */
#[derive(Serialize, Deserialize, Clone, Default)]
struct HesapListesi {
    aktif: String,
    liste: Vec<HesapOzeti>,
}

#[derive(Serialize, Deserialize, Clone)]
struct HesapOzeti {
    uuid: String,
    ad: String,
    /// İsimle (Microsoft'suz) eklenen hesap: anahtarı yok, sadece adı
    #[serde(default)]
    cevrimdisi: bool,
    /// Google'a bağlı misafir hesabı
    #[serde(default)]
    google: bool,
}

fn liste_dosyasi() -> std::path::PathBuf {
    kullanici_klasoru().join("hesaplar.json")
}

fn liste_oku() -> HesapListesi {
    std::fs::read_to_string(liste_dosyasi())
        .ok()
        .and_then(|m| serde_json::from_str(&m).ok())
        .unwrap_or_default()
}

fn liste_yaz(l: &HesapListesi) {
    if let Ok(m) = serde_json::to_string_pretty(l) {
        let _ = std::fs::write(liste_dosyasi(), m);
    }
}

fn hesap_kasasi(uuid: &str) -> Option<keyring::Entry> {
    keyring::Entry::new(KASA_SERVIS, &format!("hesap-{uuid}")).ok()
}

/// Aktif hesabı (adı ve güncel anahtarıyla) hesap listesine kaydeder
fn hatirla(o: &Oturum) {
    let Some(k) = oku() else { return };
    if o.uuid.is_empty() {
        return;
    }
    if let (Some(e), Ok(m)) = (hesap_kasasi(&o.uuid), serde_json::to_string(&k)) {
        let _ = e.set_password(&m);
    }
    let mut l = liste_oku();
    match l.liste.iter_mut().find(|x| x.uuid == o.uuid) {
        Some(x) => x.ad = o.ad.clone(),
        None => l.liste.push(HesapOzeti { uuid: o.uuid.clone(), ad: o.ad.clone(), cevrimdisi: false, google: false }),
    }
    l.aktif = o.uuid.clone();
    liste_yaz(&l);
}

pub fn hesaplar() -> Value {
    let l = liste_oku();
    json!({ "aktif": l.aktif, "liste": l.liste.iter().map(|x| json!({ "uuid": x.uuid, "ad": x.ad, "cevrimdisi": x.cevrimdisi, "google": x.google, "ayriId": crate::sunucu::ayri_kimlik(&x.uuid, &l.aktif) })).collect::<Vec<_>>() })
}

/// Launcher'a ekli bütün hesapların uuid'leri
pub fn uuidler() -> Vec<String> {
    liste_oku().liste.into_iter().map(|x| x.uuid).collect()
}

/// Kayıtlı başka bir hesaba geçer (yeniden giriş gerekmez)
pub async fn hesaba_gec(uuid: &str) -> Value {
    // İsimle eklenmiş hesap: giriş gerekmez, doğrudan o isimle açılır
    let l = liste_oku();
    if let Some(h) = l.liste.iter().find(|x| x.uuid == uuid && x.cevrimdisi) {
        return cevrimdisi_giris(&h.ad.clone());
    }
    let Some(m) = hesap_kasasi(uuid).and_then(|e| e.get_password().ok()) else {
        return json!({ "girisli": false, "hata": "Bu hesabın girişi bulunamadı, tekrar ekle." });
    };
    let Ok(k) = serde_json::from_str::<Kayit>(&m) else {
        return json!({ "girisli": false, "hata": "Bu hesabın girişi bozuk, tekrar ekle." });
    };
    kaydet(&k);
    *OTURUM.lock().unwrap() = None;
    let mut l = liste_oku();
    l.aktif = uuid.to_string();
    liste_yaz(&l);
    oturumu_yenile().await
}

/// Hesabı launcher'dan kaldırır. Aktif hesapsa sıradaki hesaba geçilir.
pub async fn hesabi_unut(uuid: &str) -> Value {
    if let Some(e) = hesap_kasasi(uuid) {
        let _ = e.delete_credential();
    }
    let mut l = liste_oku();
    l.liste.retain(|x| x.uuid != uuid);
    let aktifti = l.aktif == uuid || l.aktif.is_empty();
    liste_yaz(&l);
    if !aktifti {
        return oturumu_yenile().await;
    }
    *OTURUM.lock().unwrap() = None;
    BEKLEYEN.fetch_add(1, Ordering::SeqCst);
    sil();
    if let Some(ilk) = l.liste.first().map(|x| x.uuid.clone()) {
        return hesaba_gec(&ilk).await;
    }
    let mut l = liste_oku();
    l.aktif.clear();
    liste_yaz(&l);
    json!({ "girisli": false })
}

/// Şu an açık hesabın adı ve kimliği (internete sormadan)
pub fn mevcut() -> Option<(String, String)> {
    OTURUM.lock().unwrap().as_ref().map(|o| (o.ad.clone(), o.uuid.clone()))
}

/// Açık hesap isimle (çevrimdışı) eklenmiş mi
pub fn cevrimdisi_mi() -> bool {
    OTURUM.lock().unwrap().as_ref().is_some_and(|o| o.erisim.is_empty())
}

/* ---------- Yardımcılar ---------- */
fn profil_json(o: &Oturum) -> Value {
    let google = o.erisim.is_empty() && liste_oku().liste.iter().any(|x| x.uuid == o.uuid && x.google);
    json!({ "girisli": true, "ad": o.ad, "uuid": o.uuid, "cevrimdisi": o.erisim.is_empty(), "google": google })
}

fn xbox_hata(kod: u64) -> String {
    match kod {
        2148916233 => "Bu Microsoft hesabının Xbox profili yok. xbox.com adresinden bir kere giriş yapıp profil oluştur.".into(),
        2148916235 => "Xbox Live bu ülkede kullanılamıyor.".into(),
        2148916236 | 2148916237 => "Hesabın yetişkin doğrulaması gerekiyor (xbox.com).".into(),
        2148916238 => "Bu bir çocuk hesabı. Bir yetişkinin hesabı aileye eklemesi gerekiyor.".into(),
        _ => format!("Xbox girişi başarısız (kod {kod})."),
    }
}

async fn form_gonder(url: &str, veri: &[(&str, &str)]) -> Sonuc<(bool, Value)> {
    let r = ISTEMCI
        .post(url)
        .timeout(ISTEK_SINIRI)
        .form(veri)
        .send()
        .await
        .map_err(|_| "İnternet bağlantısı yok gibi görünüyor.".to_string())?;
    let ok = r.status().is_success();
    let j = r.json::<Value>().await.unwrap_or(json!({}));
    Ok((ok, j))
}

async fn json_gonder(url: &str, govde: Value) -> Sonuc<Value> {
    let r = ISTEMCI
        .post(url)
        .timeout(ISTEK_SINIRI)
        .header("Accept", "application/json")
        .json(&govde)
        .send()
        .await
        .map_err(|_| "İnternet bağlantısı yok gibi görünüyor.".to_string())?;
    let kod = r.status();
    let metin = r.text().await.unwrap_or_default();
    let j: Value = serde_json::from_str(&metin).unwrap_or(json!({}));
    if !kod.is_success() {
        if let Some(x) = j.get("XErr").and_then(|x| x.as_u64()) {
            return Err(xbox_hata(x));
        }
        return Err(format!("Sunucu hatası ({})", kod.as_u16()));
    }
    Ok(j)
}

/// Microsoft giriş anahtarı -> Xbox -> Minecraft oturumu
async fn msden_minecrafta(ms_erisim: &str) -> Sonuc<Oturum> {
    let xbl = json_gonder(
        "https://user.auth.xboxlive.com/user/authenticate",
        json!({
            "Properties": { "AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": format!("t={ms_erisim}") },
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT"
        }),
    )
    .await?;
    let xsts = json_gonder(
        "https://xsts.auth.xboxlive.com/xsts/authorize",
        json!({
            "Properties": { "SandboxId": "RETAIL", "UserTokens": [ metin(&xbl, "Token") ] },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        }),
    )
    .await?;
    let uhs = xsts["DisplayClaims"]["xui"][0]["uhs"].as_str().unwrap_or("").to_string();
    let mc = json_gonder(
        "https://api.minecraftservices.com/authentication/login_with_xbox",
        json!({ "identityToken": format!("XBL3.0 x={uhs};{}", metin(&xsts, "Token")) }),
    )
    .await?;
    let erisim = metin(&mc, "access_token");
    if erisim.is_empty() {
        return Err("Minecraft girişi yapılamadı.".into());
    }
    let pr = ISTEMCI
        .get("https://api.minecraftservices.com/minecraft/profile")
        .timeout(ISTEK_SINIRI)
        .bearer_auth(&erisim)
        .send()
        .await
        .map_err(|_| "İnternet bağlantısı yok gibi görünüyor.".to_string())?;
    if pr.status().as_u16() == 404 {
        return Err("Bu hesapta Minecraft Java bulunamadı.".into());
    }
    if !pr.status().is_success() {
        return Err(format!("Minecraft profili alınamadı ({}).", pr.status().as_u16()));
    }
    let p: Value = pr.json().await.h()?;
    Ok(Oturum {
        ad: metin(&p, "name"),
        uuid: metin(&p, "id"),
        erisim,
        zaman: SystemTime::now(),
    })
}

fn oturum_ayarla(o: &Oturum) {
    *OTURUM.lock().unwrap() = Some(o.clone());
    hatirla(o);
}

/* ---------- 1) Tarayıcıda (cihaz kodu) giriş ---------- */
/// Kodu ve açılacak adresi döndürür; giriş bitince "hesap-sonuc" olayı gönderilir.
pub async fn tarayici_baslat() -> Sonuc<(String, String)> {
    tarayici_baslat_ic(false).await
}

/// Giriş sonucunu launcher arayüzüne gönderir; oyundan başlatıldıysa oyun köprüsüne de bırakır.
fn sonuc_yay(oyundan: bool, v: Value) {
    if oyundan {
        *OYUN_GIRIS.lock().unwrap() = Some(v.clone());
    }
    gonder("hesap-sonuc", v);
}

/// `oyundan`: oyundaki hesap menüsünden başlatıldı. O zaman giriş bitince launcher penceresi
/// öne getirilmez (oyun açık) ve sonuç oyuna da iletilir.
pub async fn tarayici_baslat_ic(oyundan: bool) -> Sonuc<(String, String)> {
    let (ok, j) = form_gonder(
        &format!("{LIVE}/oauth20_connect.srf"),
        &[("client_id", CIHAZ_ISTEMCI), ("scope", KAPSAM), ("response_type", "device_code")],
    )
    .await?;
    let cihaz = metin(&j, "device_code");
    let kod = metin(&j, "user_code");
    if !ok || cihaz.is_empty() {
        return Err("Microsoft giriş kodu alınamadı. İnternetini kontrol et.".into());
    }
    let dogrulama = {
        let v = metin(&j, "verification_uri");
        if v.is_empty() {
            "https://www.microsoft.com/link".to_string()
        } else {
            v
        }
    };
    let adres = format!(
        "{dogrulama}?otc={}",
        url::form_urlencoded::byte_serialize(kod.as_bytes()).collect::<String>()
    );
    let bu = BEKLEYEN.fetch_add(1, Ordering::SeqCst) + 1;
    let sure = j.get("expires_in").and_then(|x| x.as_u64()).unwrap_or(900);
    let mut aralik = j.get("interval").and_then(|x| x.as_u64()).unwrap_or(5);

    tauri::async_runtime::spawn(async move {
        let bitis = Instant::now() + Duration::from_secs(sure);
        while Instant::now() < bitis {
            tokio::time::sleep(Duration::from_secs(aralik)).await;
            if BEKLEYEN.load(Ordering::SeqCst) != bu {
                return; // iptal edildi ya da yeni giriş başladı
            }
            let t = form_gonder(
                &format!("{LIVE}/oauth20_token.srf"),
                &[
                    ("client_id", CIHAZ_ISTEMCI),
                    ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                    ("device_code", cihaz.as_str()),
                ],
            )
            .await;
            let Ok((tok, tj)) = t else { continue };
            if BEKLEYEN.load(Ordering::SeqCst) != bu {
                return;
            }
            let erisim = metin(&tj, "access_token");
            if tok && !erisim.is_empty() {
                BEKLEYEN.fetch_add(1, Ordering::SeqCst);
                let sonuc = match msden_minecrafta(&erisim).await {
                    Ok(o) => {
                        kaydet(&Kayit {
                            yontem: "tarayici".into(),
                            yenileme: metin(&tj, "refresh_token"),
                        });
                        oturum_ayarla(&o);
                        if !oyundan {
                            pencereyi_one_getir();
                        }
                        profil_json(&o)
                    }
                    Err(e) => json!({ "girisli": false, "hata": e }),
                };
                sonuc_yay(oyundan, sonuc);
                return;
            }
            match metin(&tj, "error").as_str() {
                "authorization_pending" => continue,
                "slow_down" => {
                    aralik += 5;
                    continue;
                }
                e => {
                    BEKLEYEN.fetch_add(1, Ordering::SeqCst);
                    let hata = match e {
                        "authorization_declined" => "Giriş reddedildi.".to_string(),
                        "expired_token" => "Kodun süresi doldu, tekrar dene.".to_string(),
                        _ => {
                            let a = metin(&tj, "error_description");
                            format!("Giriş yapılamadı: {}", if a.is_empty() { e.to_string() } else { a })
                        }
                    };
                    sonuc_yay(oyundan, json!({ "girisli": false, "hata": hata }));
                    return;
                }
            }
        }
        if BEKLEYEN.load(Ordering::SeqCst) == bu {
            sonuc_yay(oyundan, json!({ "girisli": false, "hata": "Kodun süresi doldu, tekrar dene." }));
        }
    });
    Ok((kod, adres))
}

/// Google girişi de aynı sayacı kullanır: yeni giriş başlayınca ya da vazgeçilince eskisi durur
pub fn bekleyen_baslat() -> u64 {
    BEKLEYEN.fetch_add(1, Ordering::SeqCst) + 1
}

pub fn bekleyen_mi(bu: u64) -> bool {
    BEKLEYEN.load(Ordering::SeqCst) == bu
}

/// Google girişi bitti: misafir hesabı o adla açılır, sonuç arayüze gider
pub fn google_bitti(sonuc: Sonuc<String>) {
    BEKLEYEN.fetch_add(1, Ordering::SeqCst);
    let v = match sonuc {
        Ok(ad) => {
            let mut v = cevrimdisi_giris(&ad);
            let mut l = liste_oku();
            let aktif = l.aktif.clone();
            if let Some(h) = l.liste.iter_mut().find(|x| x.uuid == aktif) {
                h.google = true;
            }
            liste_yaz(&l);
            pencereyi_one_getir();
            v["google"] = json!(true);
            v
        }
        Err(e) => json!({ "girisli": false, "hata": e }),
    };
    gonder("hesap-sonuc", v);
}

pub fn tarayici_iptal() {
    BEKLEYEN.fetch_add(1, Ordering::SeqCst);
}

fn pencereyi_one_getir() {
    if let Some(a) = UYGULAMA.get() {
        if let Some(w) = a.get_webview_window("main") {
            let _ = w.unminimize();
            let _ = w.show();
            let _ = w.set_focus();
        }
    }
}

/* ---------- 2) Launcher penceresinde giriş ---------- */
pub async fn pencere_girisi(app: AppHandle) -> Value {
    match pencere_girisi_ic(app).await {
        Ok(o) => profil_json(&o),
        Err(e) => json!({ "girisli": false, "hata": e }),
    }
}

async fn pencere_girisi_ic(app: AppHandle) -> Sonuc<Oturum> {
    let adres = format!(
        "{LIVE}/oauth20_authorize.srf?client_id={PENCERE_ISTEMCI}&response_type=code&redirect_uri={}&scope={}&prompt=select_account",
        url::form_urlencoded::byte_serialize(DONUS.as_bytes()).collect::<String>(),
        url::form_urlencoded::byte_serialize(KAPSAM.as_bytes()).collect::<String>()
    );
    let (gonderici, alici) = tokio::sync::oneshot::channel::<Option<String>>();
    let gonderici = Arc::new(Mutex::new(Some(gonderici)));

    if let Some(eski) = app.get_webview_window("giris") {
        let _ = eski.close();
    }
    let g1 = gonderici.clone();
    let pencere = WebviewWindowBuilder::new(&app, "giris", WebviewUrl::External(adres.parse::<tauri::Url>().h()?))
        .title("Microsoft ile giriş")
        .inner_size(500.0, 650.0)
        .resizable(false)
        .center()
        .on_navigation(move |u| {
            if u.as_str().starts_with(DONUS) {
                let kod = u.query_pairs().find(|(k, _)| k == "code").map(|(_, v)| v.to_string());
                if let Some(g) = g1.lock().unwrap().take() {
                    let _ = g.send(kod);
                }
                return false;
            }
            true
        })
        .build()
        .h()?;
    let g2 = gonderici.clone();
    pencere.on_window_event(move |e| {
        if let tauri::WindowEvent::Destroyed = e {
            if let Some(g) = g2.lock().unwrap().take() {
                let _ = g.send(None);
            }
        }
    });

    let kod = alici.await.ok().flatten();
    if let Some(w) = app.get_webview_window("giris") {
        let _ = w.close();
    }
    let kod = kod.ok_or_else(|| "Giriş penceresi kapatıldı.".to_string())?;
    let (ok, t) = form_gonder(
        &format!("{LIVE}/oauth20_token.srf"),
        &[
            ("client_id", PENCERE_ISTEMCI),
            ("code", kod.as_str()),
            ("grant_type", "authorization_code"),
            ("redirect_uri", DONUS),
            ("scope", KAPSAM),
        ],
    )
    .await?;
    let erisim = metin(&t, "access_token");
    if !ok || erisim.is_empty() {
        return Err("Microsoft girişi tamamlanamadı, tekrar dene.".into());
    }
    let o = msden_minecrafta(&erisim).await?;
    kaydet(&Kayit {
        yontem: "pencere".into(),
        yenileme: metin(&t, "refresh_token"),
    });
    oturum_ayarla(&o);
    Ok(o)
}

/* ---------- Kayıtlı girişi yenileme ---------- */
/// OYNA'da hesap için internete gidilecek mi (arayüze "doğrulanıyor" yazısı için)
pub fn yenileme_gerekli() -> bool {
    match OTURUM.lock().unwrap().as_ref() {
        Some(o) => !o.erisim.is_empty() && o.yas() >= TAZE_SURE,
        None => {
            let l = liste_oku();
            !l.liste.iter().any(|x| x.uuid == l.aktif && x.cevrimdisi)
        }
    }
}

pub async fn oturumu_yenile() -> Value {
    let mevcut = OTURUM.lock().unwrap().clone();
    if let Some(o) = &mevcut {
        // İsimle açılmış hesap yenilenmez; Microsoft anahtarı hâlâ tazeyse internete sormaya gerek yok
        if o.erisim.is_empty() || o.yas() < TAZE_SURE {
            return profil_json(o);
        }
    } else {
        // Launcher açılırken: son açık hesap isimle eklenmişse onunla devam et
        let l = liste_oku();
        if let Some(h) = l.liste.iter().find(|x| x.uuid == l.aktif && x.cevrimdisi) {
            return cevrimdisi_giris(&h.ad.clone());
        }
    }
    let Some(k) = oku() else { return json!({ "girisli": false }) };
    if k.yenileme.is_empty() {
        return json!({ "girisli": false });
    }
    let sonuc = ms_yenile(&k).await.map(|(o, yeni)| {
        kaydet(&yeni);
        o
    });
    match sonuc {
        Ok(o) => {
            oturum_ayarla(&o);
            profil_json(&o)
        }
        Err(e) => {
            // Yenilenemedi ama eldeki Minecraft anahtarı hâlâ geçerli: onunla devam (oyun açılsın)
            if let Some(o) = mevcut.filter(|o| o.yas() < SON_KULLANIM) {
                log(format!("Hesap yenilenemedi ({e}); geçerli oturumla devam ediliyor."));
                return profil_json(&o);
            }
            json!({ "girisli": false, "hata": e })
        }
    }
}

/// Microsoft yenileme anahtarıyla taze Minecraft oturumu. Dönen Kayit: saklanacak (yenilenmiş) anahtar.
async fn ms_yenile(k: &Kayit) -> Sonuc<(Oturum, Kayit)> {
    let istemci = if k.yontem == "pencere" { PENCERE_ISTEMCI } else { CIHAZ_ISTEMCI };
    let zincir = async {
        let mut alanlar = vec![
            ("client_id", istemci),
            ("scope", KAPSAM),
            ("grant_type", "refresh_token"),
            ("refresh_token", k.yenileme.as_str()),
        ];
        if k.yontem == "pencere" {
            alanlar.push(("redirect_uri", DONUS));
        }
        let (ok, j) = form_gonder(&format!("{LIVE}/oauth20_token.srf"), &alanlar).await?;
        let erisim = metin(&j, "access_token");
        if !ok || erisim.is_empty() {
            return Err("Oturumun süresi dolmuş, tekrar giriş yap.".into());
        }
        let o = msden_minecrafta(&erisim).await?;
        let yeni = metin(&j, "refresh_token");
        let kayit = Kayit {
            yontem: k.yontem.clone(),
            yenileme: if yeni.is_empty() { k.yenileme.clone() } else { yeni },
        };
        Ok::<(Oturum, Kayit), String>((o, kayit))
    };
    // Takılan bir istek OYNA'yı dakikalarca bekletmesin: zincirin tamamına üst sınır
    match tokio::time::timeout(ZINCIR_SINIRI, zincir).await {
        Ok(s) => s,
        Err(_) => Err("Microsoft girişi zamanında cevap vermedi.".into()),
    }
}

/* ---------- İkinci oyun: başka bir kayıtlı hesabın oturumu ----------
"+ Bir oyun daha aç": launcher'ın açık hesabı değişmez; seçilen hesabın anahtarı kendi kasasından yenilenir
(yenilenen anahtar yine o hesabın kasasına yazılır). Aynı hesap ikinci kez de açılabilir. */
static EK_OTURUMLAR: LazyLock<Mutex<std::collections::HashMap<String, Oturum>>> = LazyLock::new(|| Mutex::new(Default::default()));

pub async fn hesap_yetkisi(uuid: &str) -> Sonuc<Oturum> {
    let l = liste_oku();
    let acik = OTURUM.lock().unwrap().as_ref().is_some_and(|o| o.uuid == uuid);
    if acik || l.aktif == uuid {
        return yetki().await.ok_or_else(|| "Hesabın girişi yenilenemedi, launcher'da tekrar giriş yap.".to_string());
    }
    let Some(h) = l.liste.iter().find(|x| x.uuid == uuid) else {
        return Err("Bu hesap launcher'da kayıtlı değil.".into());
    };
    if h.cevrimdisi {
        return Ok(Oturum {
            ad: h.ad.clone(),
            uuid: crate::cevrimdisi::uuid_hesapla(&h.ad),
            erisim: String::new(),
            zaman: SystemTime::now(),
        });
    }
    if let Some(o) = EK_OTURUMLAR.lock().unwrap().get(uuid).filter(|o| o.yas() < TAZE_SURE).cloned() {
        return Ok(o);
    }
    let kasa = hesap_kasasi(uuid);
    let m = kasa
        .as_ref()
        .and_then(|e| e.get_password().ok())
        .ok_or("Bu hesabın girişi bulunamadı, hesabı tekrar ekle.")?;
    let k: Kayit = serde_json::from_str(&m).map_err(|_| "Bu hesabın girişi bozuk, hesabı tekrar ekle.".to_string())?;
    if k.yenileme.is_empty() {
        return Err("Bu hesabın girişi bulunamadı, hesabı tekrar ekle.".into());
    }
    let (o, yeni) = ms_yenile(&k).await?;
    if let (Some(e), Ok(m)) = (kasa, serde_json::to_string(&yeni)) {
        let _ = e.set_password(&m);
    }
    EK_OTURUMLAR.lock().unwrap().insert(uuid.to_string(), o.clone());
    Ok(o)
}

/// Oyunu başlatmak ve skin işlemleri için geçerli oturum
pub async fn yetki() -> Option<Oturum> {
    let d = oturumu_yenile().await;
    if d.get("girisli") == Some(&Value::Bool(true)) {
        let o = OTURUM.lock().unwrap().clone();
        o
    } else {
        None
    }
}

pub fn cikis() -> Value {
    *OTURUM.lock().unwrap() = None;
    BEKLEYEN.fetch_add(1, Ordering::SeqCst);
    sil();
    json!({ "girisli": false })
}

/* ---------- Çevrimdışı giriş ---------- */
pub fn cevrimdisi_giris(ad: &str) -> Value {
    let ad = ad.trim().to_string();
    if !crate::cevrimdisi::gecerli_ad(&ad) {
        return json!({ "girisli": false, "hata": "Geçersiz ad. 3\u{2013}16 karakter, harf, rakam veya _ olmalı." });
    }
    let o = Oturum {
        ad: ad.clone(),
        uuid: crate::cevrimdisi::uuid_hesapla(&ad),
        erisim: String::new(),
        zaman: SystemTime::now(),
    };
    *OTURUM.lock().unwrap() = Some(o.clone());
    // Hesap listesine kalıcı yaz (hesap menüsünde görünsün, launcher yeniden açılınca hatırlansın)
    let mut l = liste_oku();
    match l.liste.iter_mut().find(|x| x.uuid == o.uuid) {
        Some(x) => {
            x.ad = o.ad.clone();
            x.cevrimdisi = true;
        }
        None => l.liste.push(HesapOzeti { uuid: o.uuid.clone(), ad: o.ad.clone(), cevrimdisi: true, google: false }),
    }
    l.aktif = o.uuid.clone();
    liste_yaz(&l);
    profil_json(&o)
}

/* ---------- Giriş sayfasını açma ---------- */
/// Adresi bilgisayarın varsayılan tarayıcısında açar (Chrome, Opera, Firefox, Edge… ne seçiliyse).
pub fn edge_ac(app: &AppHandle, adres: &str) {
    if !adres.starts_with("https://") {
        return;
    }
    use tauri_plugin_opener::OpenerExt;
    let _ = app.opener().open_url(adres, None::<&str>);
}
