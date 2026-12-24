// KCZ Launcher (Tauri) - ana kısım: arayüzün çağırdığı komutlar, pencere, güncelleme.
mod afk;
mod ayarlar;
mod cekirdek;
mod isit;
mod cokme;
mod discord;
mod foto;
mod goruntu;
mod cevrimdisi;
mod hesap;
mod istemci;
mod java;
mod kasa;
mod site_giris;
mod kisayol;
mod klip;
mod klip_duzen;
#[cfg(windows)]
mod klip_ses;
mod sifre;
mod simge;
mod modlar;
mod modonar;
mod modpaket;
mod onar;
mod ortak;
mod oyun;
mod otoayar;
mod performans;
mod ping;
mod profil;
mod skin;
mod sunucu;
#[cfg(target_os = "linux")]
mod ses_yerel;
mod sunucular;
mod sure;
mod surumler;
mod uyum;
mod yedek;
mod yukleyici;

use ortak::*;
use regex::Regex;
use serde_json::{json, Value};
use std::sync::{LazyLock, Mutex};
use tauri::{AppHandle, Emitter, Manager, WindowEvent};
use tauri_plugin_dialog::DialogExt;
use tauri_plugin_opener::OpenerExt;
use tauri_plugin_updater::UpdaterExt;

/* =========================================================
Oyun durumu (açıldı / kapandı) - pencere, süre, eksik mod
========================================================= */
static SON_ACILIS: LazyLock<Mutex<Option<Value>>> = LazyLock::new(|| Mutex::new(None));

fn ana_pencere() -> Option<tauri::WebviewWindow> {
    UYGULAMA.get().and_then(|a| a.get_webview_window("main"))
}

/// Launcher uyuyor mu? (Oyun açıkken arayüz kapatıldı, sadece tepsi simgesi var.)
static UYUYOR: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

/// Uyanınca yeni açılan arayüze gönderilecek son oyun durumu
static SON_DURUM: LazyLock<Mutex<Option<Value>>> = LazyLock::new(|| Mutex::new(None));

/// Oyun açıkken arayüzü (WebView2) tamamen kapatır: yüzlerce MB bellek oyuna
/// kalır, arka planda hiçbir şey çizilmez. Oyun ve tepsi simgesi çalışmaya devam eder.
fn uyut() {
    if !TEPSI_VAR.load(std::sync::atomic::Ordering::SeqCst) {
        // Tepsi yoksa geri açacak bir yer kalmaz: sadece küçült
        if let Some(w) = ana_pencere() {
            let _ = w.minimize();
        }
        return;
    }
    // Grup sesi açıksa konuşma kesilmesin: pencere kapatılmaz, sadece gizlenir
    if sunucu::GRUP_SES.load(std::sync::atomic::Ordering::SeqCst) {
        if let Some(w) = ana_pencere() {
            pencere_boyutunu_kaydet();
            let _ = w.hide();
        }
        return;
    }
    if let Some(w) = ana_pencere() {
        pencere_boyutunu_kaydet();
        UYUYOR.store(true, std::sync::atomic::Ordering::SeqCst);
        let _ = w.destroy();
        log("Launcher uyku modunda (oyun açık).");
    }
}

/// Ana pencereyi oluşturur. Hafif modda pencere saydam değil, düz olur: Windows saydam
/// pencereyi daha pahalı bir yoldan çizdiği için zayıf bilgisayarda kasma yapıyordu.
/// Pencerenin solunda görünmeyen pay: sol kenardaki kibrit (Launcher / KCZ AFK geçişi) üstüne gelince buraya açılır.
/// Launcher'ın görünen boyutu değişmez (kaydedilen boyuta eklenir, kaydederken çıkarılır). Hafif modda pencere saydam
/// olmadığı için pay yok, kibrit içeri açılır. Arayüzdeki --pay (style.css) ile aynı olmalı.
pub const KIBRIT_PAYI: f64 = 124.0;
fn kibrit_payi() -> f64 {
    if ayarlar::getir().hafif_mi() {
        0.0
    } else {
        KIBRIT_PAYI
    }
}

fn ana_pencere_kur(app: &AppHandle) -> tauri::Result<tauri::WebviewWindow> {
    let mut ayar = app
        .config()
        .app
        .windows
        .iter()
        .find(|w| w.label == "main")
        .cloned()
        .ok_or_else(|| std::io::Error::other("ana pencere ayarı yok"))?;
    let duz = ayarlar::getir().hafif_mi();
    ayar.create = true;
    ayar.transparent = !duz;
    if !duz {
        ayar.min_width = ayar.min_width.map(|m| m + KIBRIT_PAYI);
    }
    // Windows (WebView2): sesli sohbet için mikrofon izni sorulmasın (pencere gizliyken soru görünmez,
    // ses takılır) ve gelen ses kullanıcı tıklamadan çalabilsin. İlk üçü Tauri'nin kendi varsayılanları.
    #[cfg(windows)]
    {
        ayar.additional_browser_args = Some(
            "--disable-features=msWebOOUI,msPdfOOUI,msSmartScreenProtection --use-fake-ui-for-media-stream --autoplay-policy=no-user-gesture-required"
                .into(),
        );
    }
    if duz {
        ayar.background_color = Some(tauri::webview::Color(10, 10, 11, 255));
    }
    tauri::WebviewWindowBuilder::from_config(app, &ayar)?
        .initialization_script(if duz { "window.__KCZ_DUZ = true;" } else { "window.__KCZ_DUZ = false;" })
        .on_page_load(|_, yuk| {
            if yuk.event() == tauri::webview::PageLoadEvent::Finished {
                // Arayüzün dinleyicileri kurulsun diye biraz bekle, sonra durumu bildir
                tauri::async_runtime::spawn(async {
                    tokio::time::sleep(std::time::Duration::from_millis(1500)).await;
                    let d = SON_DURUM.lock().unwrap().take();
                    if let Some(d) = d {
                        gonder("oyun-durum", d);
                    }
                });
            }
        })
        .build()
}

/// Uyuyan launcher'ın arayüzünü yeniden oluşturur. Ana iş parçacığını
/// kilitlememek için arka planda yapılır (Windows'ta gerekli).
/// Sesli sohbet oyunda açılınca: uyuyan launcher'ı görünmeden geri başlat (ses onun içinde çalışır)
pub fn sessizce_uyandir() {
    if !UYUYOR.load(std::sync::atomic::Ordering::SeqCst) {
        return;
    }
    let Some(app) = UYGULAMA.get().cloned() else { return };
    UYUYOR.store(false, std::sync::atomic::Ordering::SeqCst);
    tauri::async_runtime::spawn(async move {
        match ana_pencere_kur(&app) {
            Ok(w) => {
                pencere_olaylari(&w);
                log("Sesli sohbet için launcher arka planda açıldı.");
            }
            Err(e) => {
                UYUYOR.store(true, std::sync::atomic::Ordering::SeqCst);
                log(format!("Sesli sohbet için launcher açılamadı: {e}"));
            }
        }
    });
}

fn uyandir(app: &AppHandle) {
    if app.get_webview_window("main").is_some() {
        pencereyi_goster(app);
        return;
    }
    let app = app.clone();
    tauri::async_runtime::spawn(async move {
        let kur = ana_pencere_kur(&app);
        match kur {
            Ok(w) => {
                UYUYOR.store(false, std::sync::atomic::Ordering::SeqCst);
                let p = ayarlar::getir().pencere;
                let _ = w.set_size(tauri::LogicalSize::new(p.w as f64 + kibrit_payi(), p.h as f64));
                let _ = w.center();
                pencere_olaylari(&w);
                let _ = w.show();
                let _ = w.set_focus();
                log("Launcher uyandı.");
            }
            Err(e) => log(format!("Launcher penceresi açılamadı: {e}")),
        }
    });
}

/// Oyunun açıldığı an (ms): oyun sonu özetinin bu oyuna ait olduğunu anlamak için
static OYUN_BASLADI_MS: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

pub fn oyun_durumu(mut veri: Value) {
    // Kaç oyun açık ("+ Bir oyun daha aç"): arayüz düğmeyi ve sayıyı buna göre gösterir
    veri["adet"] = json!(oyun::acik_oyun_sayisi());
    veri["hesaplar"] = json!(oyun::acik_hesaplar());
    let ek = veri["ek"].as_bool().unwrap_or(false);
    let kalan = veri["kalan"].as_u64().unwrap_or(0);
    let tur = veri["tur"].as_str().unwrap_or("").to_string();
    // İkinci oyun açıldı (süre, Discord, launcher'ı gizleme ilk oyunla zaten yapıldı) ya da bir oyun kapandı
    // ama başkası hâlâ açık (süre, Discord, oyun sonu özeti ve launcher'ın geri gelmesi son oyun kapanınca)
    let yan_oyun = (tur == "acik" && ek) || (tur == "kapandi" && kalan > 0);
    match veri["tur"].as_str() {
        _ if yan_oyun => {
            // Kapanan oyun çöktüyse sadece onun çökmesine bak
            let kod = veri["kod"].as_i64().unwrap_or(0);
            if tur == "kapandi" && kod != 0 && kod != 130 && kod != 143 {
                veri["cokme"] = cokme::incele(kod as i32);
            }
            // Launcher uyuyorsa: uyanınca güncel oyun sayısıyla "oyun açık" görünsün
            if UYUYOR.load(std::sync::atomic::Ordering::SeqCst) {
                *SON_DURUM.lock().unwrap() = Some(json!({
                    "tur": "acik", "sessiz": true, "surum": veri["surum"], "adet": veri["adet"], "hesaplar": veri["hesaplar"]
                }));
            }
        }
        Some("acik") => {
            let simdi = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(0);
            OYUN_BASLADI_MS.store(simdi, std::sync::atomic::Ordering::SeqCst);
            sure::basla();
            discord::oynuyor(veri["surum"].as_str().unwrap_or(""));
            {
                let a = ayarlar::getir();
                let sunucu = (a.aktif_secim != "profil" && !a.secili_sunucu.is_empty()).then(|| a.secili_sunucu.clone());
                sunucu::oyun_durumu(true, sunucu);
            }
            if let Some(app) = UYGULAMA.get() {
                goruntu::izlemeyi_baslat(app.clone());
            }
            klip::oyun_acildi();
            let a = ayarlar::getir();
            // Düşük sistemde launcher hiç bellek/işlemci kullanmasın: tamamen kapanır, oyun kapanınca geri gelir
            // Karar Ayarlar > Performans > "Oyun açılınca launcher" seçiminde (açık / küçül / kapan)
            if a.launcher_uyusun && a.istemci.yakin_ses && cfg!(not(target_os = "linux")) {
                // Sesli sohbet launcher'ın içinde çalışıyor: kapatma, sadece küçült
                if let Some(w) = ana_pencere() {
                    let _ = w.minimize();
                }
            } else if a.launcher_uyusun {
                *SON_DURUM.lock().unwrap() = Some(veri.clone());
                uyut();
            } else if a.oyun_acilinca_gizle {
                if let Some(w) = ana_pencere() {
                    let _ = w.minimize();
                }
            }
        }
        Some("kapandi") => {
            sure::bitir();
            discord::temizle();
            sunucu::oyun_durumu(false, None);
            goruntu::izlemeyi_durdur();
            klip::oyun_kapandi();
            // Oyunun içindeki KCZ menüsünden yapılan değişiklikleri al
            istemci::ayar_geri_oku();
            // KCZ Client ölçtüyse: otomatik ayar, geçmiş ve oyun sonu özeti
            if let Some(o) = istemci::oturum_oku(OYUN_BASLADI_MS.load(std::sync::atomic::Ordering::SeqCst)) {
                let otomatik = otoayar::calistir(&o);
                let sunucu = SON_ACILIS
                    .lock()
                    .unwrap()
                    .as_ref()
                    .and_then(|a| a.get("hedefSunucu").and_then(Value::as_str).map(String::from));
                otoayar::gecmise_ekle(&o, otomatik.as_ref(), sunucu);
                if let Some(d) = otomatik {
                    veri["otomatik"] = d;
                }
                if ayarlar::getir().performans_ozeti {
                    veri["performans"] = o;
                    if let Some(p) = istemci::onceki_oturum() {
                        veri["oncekiPerformans"] = p;
                    }
                    veri["sistem"] = cekirdek::bilgi();
                }
            }
            // Fabric "Incompatible mods / ... which is missing" hatası: eksik modları bul
            let metin = kayit_metni();
            static EKSIK: LazyLock<Regex> =
                LazyLock::new(|| Regex::new(r"requires [^\n]*? of ([A-Za-z0-9_.\-]+), which is missing").unwrap());
            let mut eksik: Vec<String> = vec![];
            for c in EKSIK.captures_iter(&metin) {
                let id = c[1].to_string();
                if !eksik.contains(&id) {
                    eksik.push(id);
                }
            }
            // Mod kurulu ama eski: "requires version X or later of mod 'Ad' (id), but only the wrong version is present".
            // Sadece yenisi istenince (or later): en yeni sürümü kurmak düzeltir
            static ESKI: LazyLock<Regex> = LazyLock::new(|| {
                Regex::new(r"requires [^\n]*? or later of (?:mod )?(?:'[^'\n]*' \()?([A-Za-z0-9_.\-]+)\)?, but only the wrong version is present").unwrap()
            });
            for c in ESKI.captures_iter(&metin) {
                let id = c[1].to_string();
                if !["minecraft", "java", "fabricloader", "kcz-client"].contains(&id.as_str()) && !eksik.contains(&id) {
                    eksik.push(id);
                }
            }
            let uyumsuz = uyum::hatadaki_ciftler(&metin);
            if !eksik.is_empty() || !uyumsuz.is_empty() {
                let satirlar: Vec<&str> = metin
                    .lines()
                    .filter(|x| x.contains("which is missing") || x.contains("wrong version is present") || x.contains("Install "))
                    .take(6)
                    .collect();
                veri["modHatasi"] = json!({ "eksik": eksik, "uyumsuz": uyumsuz, "satirlar": satirlar });
            } else {
                // Hatayla kapandıysa (oyuncu kapatmadıysa) sebebini bul
                let kod = veri["kod"].as_i64().unwrap_or(0);
                if kod != 0 && kod != 130 && kod != 143 {
                    veri["cokme"] = cokme::incele(kod as i32);
                }
            }
            if UYUYOR.load(std::sync::atomic::Ordering::SeqCst) {
                // Arayüz yeniden açılınca bu durum ona iletilir (eksik mod uyarısı dahil)
                *SON_DURUM.lock().unwrap() = Some(veri.clone());
                if let Some(app) = UYGULAMA.get() {
                    uyandir(app);
                }
            } else if let Some(w) = ana_pencere() {
                let _ = w.unminimize();
                let _ = w.show();
                let _ = w.set_focus();
            }
        }
        _ => {}
    }
    gonder("oyun-durum", veri);
}

/* =========================================================
Ayarlar ve hesap
========================================================= */
#[tauri::command]
fn ayarlar_getir() -> Value {
    serde_json::to_value(ayarlar::getir()).unwrap_or(Value::Null)
}

#[tauri::command]
fn ayarlar_kaydet(yeni: Value) -> Value {
    let gizlilik = yeni.get("durumPaylas").is_some() || yeni.get("istatistikGonder").is_some();
    let a = serde_json::to_value(ayarlar::kaydet(&yeni)).unwrap_or(Value::Null);
    // Oyun açıkken klip kaydı açıldı/kapandı ya da süresi değişti
    klip::ayar_degisti();
    // Gizlilik seçimi değişti: hemen uygulansın (5 dakikalık bildirimi beklemesin)
    if gizlilik {
        tauri::async_runtime::spawn(sunucu::kalp_atisi());
    }
    a
}

#[tauri::command]
async fn hesap_durum() -> Value {
    hesap::oturumu_yenile().await
}

#[tauri::command]
fn hesap_cevrimdisi_giris(ad: String) -> Value {
    hesap::cevrimdisi_giris(&ad)
}

#[tauri::command]
async fn hesap_pencere_giris(app: AppHandle) -> Value {
    hesap::pencere_girisi(app).await
}

#[tauri::command]
async fn hesap_tarayici_baslat(app: AppHandle) -> Value {
    match hesap::tarayici_baslat().await {
        Ok((kod, adres)) => {
            hesap::edge_ac(&app, &adres);
            json!({ "ok": true, "kod": kod, "adres": adres })
        }
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

#[tauri::command]
fn edge_ac(app: AppHandle, adres: String) {
    hesap::edge_ac(&app, &adres);
}

#[tauri::command]
fn hesap_tarayici_iptal() {
    hesap::tarayici_iptal();
}

#[tauri::command]
fn hesap_listesi() -> Value {
    hesap::hesaplar()
}

#[tauri::command]
async fn hesap_gec(uuid: String) -> Value {
    skin::profili_unut();
    hesap::hesaba_gec(&uuid).await
}

#[tauri::command]
async fn hesap_unut(uuid: String) -> Value {
    skin::profili_unut();
    hesap::hesabi_unut(&uuid).await
}

#[tauri::command]
fn hesap_cikis() -> Value {
    skin::profili_unut();
    hesap::cikis()
}

/* =========================================================
Skinler ve süre
========================================================= */
#[tauri::command]
async fn skin_liste() -> Value {
    skin::liste().await
}

#[tauri::command]
async fn kafa_dokusu(kimlik: String) -> Option<String> {
    skin::kafa_dokusu(&kimlik).await
}

#[tauri::command]
async fn skin_isim_ekle(isim: String) -> Value {
    match skin::isimden_ekle(&isim).await {
        Ok(()) => json!({ "ok": true }),
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

#[tauri::command]
async fn skin_dosya_ekle(app: AppHandle, ince: bool) -> Value {
    let (gonderici, alici) = tokio::sync::oneshot::channel();
    app.dialog()
        .file()
        .set_title("Skin dosyası seç")
        .add_filter("Minecraft skini (PNG)", &["png"])
        .pick_file(move |p| {
            let _ = gonderici.send(p);
        });
    let Some(Some(secilen)) = alici.await.ok() else {
        return json!({ "ok": false });
    };
    let Ok(yol) = secilen.into_path() else {
        return json!({ "ok": false });
    };
    match skin::dosyadan_ekle(&yol, ince) {
        Ok(()) => json!({ "ok": true }),
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

#[tauri::command]
fn skin_kaldir(sira: usize) -> Value {
    skin::kaldir(sira);
    json!({ "ok": true })
}

#[tauri::command]
async fn skin_giy(kaynak: Value) -> Value {
    match skin::giy(&kaynak).await {
        Ok(cevrimdisi) => {
            // İsimle hesapta yeni skin arkadaşlara da gitsin
            if cevrimdisi {
                tauri::async_runtime::spawn(skin::paylas(true));
            }
            json!({ "ok": true, "cevrimdisi": cevrimdisi })
        }
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

#[tauri::command]
fn skin_gizle(anahtar: String) -> Value {
    skin::gizle(&anahtar);
    json!({ "ok": true })
}

#[tauri::command]
async fn skin_yenile() -> Value {
    skin::yenile().await
}

#[tauri::command]
fn skin_gizlenenleri_geri() -> Value {
    skin::gizlenenleri_geri();
    json!({ "ok": true })
}

#[tauri::command]
async fn pelerin_liste() -> Value {
    sonuc_json(skin::pelerinler().await)
}

#[tauri::command]
async fn pelerin_tak(id: String) -> Value {
    sonuc_json(skin::pelerin_tak(&id).await.map(|_| true))
}

#[tauri::command]
fn sure_hafta() -> Value {
    sure::hafta()
}

/// Öneri kartlarındaki bağlantılar (sadece Modrinth)
#[tauri::command]
fn dis_ac(app: AppHandle, adres: String) {
    // Galeri "Discord'a gönder": resim panoya kopyalanır, Discord uygulaması açılır
    if adres.starts_with("https://modrinth.com/") || adres == "discord://-/channels/@me" {
        let _ = app.opener().open_url(adres, None::<&str>);
    }
}

/* =========================================================
Güncelleme (kcz.com.tr üzerinden)
========================================================= */
static GUNCELLEME: LazyLock<Mutex<Value>> = LazyLock::new(|| Mutex::new(json!({ "tur": "bilinmiyor" })));
static BEKLEYEN_GUNCELLEME: LazyLock<Mutex<Option<tauri_plugin_updater::Update>>> = LazyLock::new(|| Mutex::new(None));
static INEN_GUNCELLEME: LazyLock<Mutex<Option<Vec<u8>>>> = LazyLock::new(|| Mutex::new(None));

fn guncelleme_bildir(d: Value) {
    *GUNCELLEME.lock().unwrap() = d.clone();
    gonder("guncelleme", d);
}

/// Son denetimin zamanı (saniye). Odak/zamanlayıcı denetimleri buna bakıp boşuna istek atmaz.
static SON_DENETIM: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

fn simdi_sn() -> u64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0)
}

/// Son denetimden en az `aralik` saniye geçtiyse denetle; yoksa hiçbir şey yapma.
async fn guncelleme_gerekirse(app: AppHandle, aralik: u64) {
    let son = SON_DENETIM.load(std::sync::atomic::Ordering::SeqCst);
    if simdi_sn().saturating_sub(son) < aralik {
        return;
    }
    // Yeni sürüm zaten bulunduysa tekrar sormaya gerek yok
    let tur = GUNCELLEME.lock().unwrap()["tur"].as_str().unwrap_or("").to_string();
    if matches!(tur.as_str(), "var" | "iniyor" | "hazir" | "bakiliyor") {
        return;
    }
    guncelleme_bak(app).await;
}

/// (güncelleme, beta mı). Beta izni olanda önce beta sürüme bakılır; yoksa ya da açılamazsa herkesin sürümü.
async fn guncelleme_ara(app: &AppHandle) -> Result<Option<(tauri_plugin_updater::Update, bool)>, String> {
    if let Some(s) = sunucu::beta_surumu().await {
        let adresler: Vec<url::Url> = [
            format!("https://kcz.com.tr/surum/{s}/latest.json"),
        ]
        .iter()
        .filter_map(|a| url::Url::parse(a).ok())
        .collect();
        if !adresler.is_empty() {
            match app.updater_builder().endpoints(adresler).and_then(|b| b.build()) {
                Ok(u) => match u.check().await {
                    Ok(Some(g)) => return Ok(Some((g, true))),
                    Ok(None) => {}
                    Err(e) => log(format!("Beta sürüm denetlenemedi: {e}")),
                },
                Err(e) => log(format!("Beta sürüm denetlenemedi: {e}")),
            }
        }
    }
    let u = app.updater().map_err(|e| e.to_string())?;
    let g = u.check().await.map_err(|e| e.to_string())?;
    Ok(g.map(|g| (g, false)))
}

async fn guncelleme_bak(app: AppHandle) {
    SON_DENETIM.store(simdi_sn(), std::sync::atomic::Ordering::SeqCst);
    if cfg!(debug_assertions) {
        guncelleme_bildir(json!({ "tur": "gelistirme" }));
        return;
    }
    let tur = GUNCELLEME.lock().unwrap()["tur"].as_str().unwrap_or("").to_string();
    if tur == "iniyor" || tur == "hazir" {
        return;
    }
    guncelleme_bildir(json!({ "tur": "bakiliyor" }));
    match guncelleme_ara(&app).await {
        Ok(Some((u, beta))) => {
            let surum = u.version.clone();
            *BEKLEYEN_GUNCELLEME.lock().unwrap() = Some(u);
            guncelleme_bildir(json!({ "tur": "var", "surum": surum, "beta": beta }));
        }
        Ok(None) => guncelleme_bildir(json!({ "tur": "yok" })),
        Err(e) => guncelleme_bildir(json!({ "tur": "hata", "hata": e })),
    }
}

#[tauri::command]
fn guncelleme_durum() -> Value {
    GUNCELLEME.lock().unwrap().clone()
}

#[tauri::command]
fn guncelleme_denetle(app: AppHandle) -> bool {
    sunucu::beta_sifirla();
    tauri::async_runtime::spawn(guncelleme_bak(app));
    true
}

#[tauri::command]
async fn guncelleme_indir() -> Value {
    let u = BEKLEYEN_GUNCELLEME.lock().unwrap().clone();
    let Some(u) = u else {
        return json!({ "ok": false, "hata": "Önce güncelleme denetlenmeli." });
    };
    guncelleme_bildir(json!({ "tur": "iniyor", "yuzde": 0 }));
    let mut inen: u64 = 0;
    let mut son = std::time::Instant::now();
    let sonuc = u
        .download(
            |parca, toplam| {
                inen += parca as u64;
                if let Some(t) = toplam {
                    if t > 0 && son.elapsed().as_millis() > 250 {
                        son = std::time::Instant::now();
                        guncelleme_bildir(json!({ "tur": "iniyor", "yuzde": inen * 100 / t }));
                    }
                }
            },
            || {},
        )
        .await;
    match sonuc {
        Ok(b) => {
            *INEN_GUNCELLEME.lock().unwrap() = Some(b);
            guncelleme_bildir(json!({ "tur": "hazir", "surum": u.version }));
            json!({ "ok": true })
        }
        Err(e) => {
            guncelleme_bildir(json!({ "tur": "hata", "hata": e.to_string() }));
            json!({ "ok": false, "hata": e.to_string() })
        }
    }
}

/// Kurulum, kilitli kalan eski exe'yi silmek yerine "kcz-launcher.eskiN.exe" yapıp yenisini yazar
/// (kurulum-kancalari.nsh). Açılışta bunları temizle; başka program hâlâ tutuyorsa sessizce geç.
fn eski_exeleri_sil() {
    if !cfg!(windows) {
        return;
    }
    let Some(klasor) = std::env::current_exe().ok().and_then(|e| e.parent().map(|p| p.to_path_buf())) else {
        return;
    };
    let Ok(liste) = std::fs::read_dir(&klasor) else {
        return;
    };
    for g in liste.flatten() {
        let ad = g.file_name().to_string_lossy().to_lowercase();
        if ad.starts_with("kcz-launcher.eski") && ad.ends_with(".exe") {
            let _ = std::fs::remove_file(g.path());
        }
    }
}

#[tauri::command]
fn guncelleme_kur(app: AppHandle) -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Önce oyunu kapat, sonra güncelle." });
    }
    let u = BEKLEYEN_GUNCELLEME.lock().unwrap().clone();
    let b = INEN_GUNCELLEME.lock().unwrap().clone();
    let (Some(u), Some(b)) = (u, b) else {
        return json!({ "ok": false, "hata": "Güncelleme henüz inmedi." });
    };
    sure::bitir();
    match u.install(b) {
        Ok(()) => app.restart(),
        Err(e) => json!({ "ok": false, "hata": e.to_string() }),
    }
}

/* =========================================================
Modlar
========================================================= */
struct ModProfili {
    tur: String,
    mc: String,
    yukleyici: String,
    sunucu: Option<String>,
}

/// Genel profil, sunucuya özel profil ya da kayıtlı sürüm profili ("profil:<id>")
fn mod_profili(o: &Value) -> ModProfili {
    let a = ayarlar::getir();
    let tur = match o["tur"].as_str() {
        Some("shader") => "shader",
        Some("paket") => "paket",
        _ => "mod",
    }
    .to_string();
    let anahtar = o["sunucu"].as_str().unwrap_or("").to_string();
    if let Some(id) = anahtar.strip_prefix("profil:") {
        if let Some(p) = a.profiller.iter().find(|x| x.id == id) {
            return ModProfili {
                tur,
                mc: p.surum.clone(),
                yukleyici: p.yukleyici.clone(),
                sunucu: Some(anahtar),
            };
        }
    }
    if let Some(sp) = a.sunucu_profilleri.get(&anahtar) {
        return ModProfili {
            tur,
            mc: sp.surum.clone(),
            yukleyici: sp.yukleyici.clone(),
            sunucu: Some(anahtar),
        };
    }
    ModProfili {
        tur,
        mc: a.mc_surum,
        yukleyici: a.yukleyici,
        sunucu: None,
    }
}

#[tauri::command]
async fn mod_ara(o: Value) -> Value {
    let p = mod_profili(&o);
    let sonuc = modlar::ara(
        o["sorgu"].as_str().unwrap_or(""),
        &p.tur,
        &p.mc,
        &p.yukleyici,
        p.sunucu.as_deref(),
        o["sira"].as_str().unwrap_or("relevance"),
        o["sayfa"].as_u64().unwrap_or(0),
    )
    .await;
    sonuc_json(sonuc)
}

#[tauri::command]
fn mod_sunucu_sayilari() -> Value {
    let a = ayarlar::getir();
    let mut s = serde_json::Map::new();
    for (adres, sp) in &a.sunucu_profilleri {
        s.insert(adres.clone(), json!(modlar::mod_sayisi(&sp.yukleyici, &sp.surum, Some(adres))));
    }
    for p in &a.profiller {
        let anahtar = format!("profil:{}", p.id);
        let n = if p.yukleyici == "vanilla" {
            0
        } else {
            modlar::mod_sayisi(&p.yukleyici, &p.surum, Some(&anahtar))
        };
        s.insert(anahtar, json!(n));
    }
    Value::Object(s)
}

#[tauri::command]
async fn mod_yukle(o: Value) -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Oyun açıkken mod kurulamaz." });
    }
    let p = mod_profili(&o);
    let sonuc = modlar::yukle(o["proje"].as_str().unwrap_or(""), &p.tur, &p.mc, &p.yukleyici, p.sunucu.as_deref()).await;
    // Kaynak paketi ve shader kurulunca hemen kullanılır hâle gelsin. Shader seçilince oyun Iris + Sodium
    // ile açılır (ikisini de launcher kendisi kurar).
    if sonuc.is_ok() && (p.tur == "paket" || p.tur == "shader") {
        if let Some(d) = modlar::dosya_adi(o["proje"].as_str().unwrap_or(""), &p.tur, &p.mc, &p.yukleyici, p.sunucu.as_deref()) {
            if p.tur == "paket" {
                istemci::kaynak_paketini_ac(&d);
            } else {
                istemci::shaderi_sec(&d);
            }
        }
    }
    sonuc_json(sonuc)
}

#[tauri::command]
fn mod_liste(o: Value) -> Value {
    let p = mod_profili(&o);
    sonuc_json::<Vec<Value>>(Ok(modlar::liste(&p.tur, &p.mc, &p.yukleyici, p.sunucu.as_deref())))
}

/// Kurulu içeriğin güncellemeleri (Modlar > Yüklü)
#[tauri::command]
async fn mod_guncellemeler(o: Value) -> Value {
    let p = mod_profili(&o);
    sonuc_json(modlar::guncellemeler(&p.tur, &p.mc, &p.yukleyici, p.sunucu.as_deref()).await)
}

#[tauri::command]
async fn mod_guncelle(o: Value) -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Oyun açıkken mod güncellenemez." });
    }
    let p = mod_profili(&o);
    sonuc_json(modlar::guncelle(o["proje"].as_str().unwrap_or(""), &p.tur, &p.mc, &p.yukleyici, p.sunucu.as_deref()).await)
}

/// Onarılacak profil: son açılan (launcher yeniden açıldıysa kayıttan), yoksa seçili olan: (sürüm, yükleyici, sunucu/profil)
fn onarilacak() -> (String, String, Option<String>) {
    let son = SON_ACILIS.lock().unwrap().clone();
    let kayitli = modlar::son_esitleme();
    if let Some(a) = son {
        let (mc, mut y) = (metin(&a, "mc"), metin(&a, "yukleyici"));
        let sunucu = a["sunucu"].as_str().map(String::from);
        // "Vanilla" seçiliyken KCZ Client için Fabric ile açılmış olabilir
        if y == "vanilla" {
            if let Some((_, y2, ..)) = kayitli.filter(|k| k.0 == mc && k.2 == sunucu) {
                y = y2;
            }
        }
        if !mc.is_empty() {
            return (mc, y, sunucu);
        }
    } else if let Some((mc, y, sunucu, _)) = kayitli {
        return (mc, y, sunucu);
    }
    let a = ayarlar::getir();
    (a.mc_surum, a.yukleyici, None)
}

/// "Onar": son açılan (yoksa seçili) profil için mod, önbellek, oyun dosyaları ve Java onarımı
#[tauri::command]
async fn oyunu_onar() -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Oyun açıkken ya da başka bir işlem sürerken onarılamaz." });
    }
    let (mc, y, sunucu) = onarilacak();
    sonuc_json(Ok(onar::onar(&mc, &y, sunucu.as_deref()).await))
}

#[tauri::command]
fn oyun_ayarlarini_sifirla() -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Oyun açıkken ayarlar sıfırlanamaz." });
    }
    sonuc_json(onar::ayarlari_sifirla())
}

#[tauri::command]
async fn mod_eksikleri_kur(eksik: Vec<String>) -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Oyun açıkken ya da başka bir işlem sürerken onarılamaz." });
    }
    let (mc, y, sunucu) = onarilacak();
    if !["fabric", "quilt", "forge", "neoforge"].contains(&y.as_str()) {
        return json!({ "ok": false, "hata": "Bu profilde mod yükleyici yok." });
    }
    let eksik: Vec<String> = eksik.into_iter().take(20).collect();
    sonuc_json(Ok(modonar::onar(&mc, &y, sunucu.as_deref(), &eksik).await))
}

#[tauri::command]
fn oyun_son_acilis() -> Value {
    SON_ACILIS.lock().unwrap().clone().unwrap_or(Value::Null)
}

#[tauri::command]
fn mod_ac_kapat(o: Value) -> Value {
    let p = mod_profili(&o);
    sonuc_json(modlar::ac_kapat(
        &p.tur,
        &p.mc,
        &p.yukleyici,
        p.sunucu.as_deref(),
        o["dosya"].as_str().unwrap_or(""),
        o["acik"].as_bool().unwrap_or(false),
    ))
}

#[tauri::command]
fn mod_sil(o: Value) -> Value {
    let p = mod_profili(&o);
    sonuc_json(modlar::sil(
        &p.tur,
        &p.mc,
        &p.yukleyici,
        p.sunucu.as_deref(),
        o["dosya"].as_str().unwrap_or(""),
    ))
}

#[tauri::command]
fn mod_klasor(app: AppHandle, o: Value) {
    let p = mod_profili(&o);
    let k = modlar::hedef_klasor(&p.tur, &p.yukleyici, &p.mc, p.sunucu.as_deref());
    let _ = app.opener().open_path(k.display().to_string(), None::<&str>);
}

#[tauri::command]
fn config_liste() -> Value {
    sonuc_json::<Vec<Value>>(Ok(modlar::config_liste()))
}

#[tauri::command]
fn config_oku(yol: String) -> Value {
    sonuc_json(modlar::config_oku(&yol))
}

#[tauri::command]
fn config_yaz(yol: String, metin: String) -> Value {
    sonuc_json(modlar::config_yaz(&yol, &metin))
}

#[tauri::command]
fn config_klasor(app: AppHandle) {
    let _ = app.opener().open_path(modlar::config_klasoru().display().to_string(), None::<&str>);
}

/* =========================================================
Sunucular ve sürümler
========================================================= */
#[tauri::command]
fn sunucu_liste() -> Value {
    Value::Array(sunucular::listele(&oyun_klasoru()))
}

#[tauri::command]
async fn sunucu_sorgula(adres: String) -> Value {
    ping::sorgula(&adres).await
}

#[tauri::command]
fn sunucu_ekle(ad: String, adres: String) -> Value {
    sonuc_json(sunucular::ekle(&oyun_klasoru(), &ad, &adres))
}

#[tauri::command]
fn sunucu_sil(adres: String) -> Value {
    sonuc_json(sunucular::sil(&oyun_klasoru(), &adres))
}

#[tauri::command]
fn sunucu_dis_sayisi() -> usize {
    sunucular::dis_sayisi()
}

#[tauri::command]
fn sunucu_ice_aktar() -> Value {
    sonuc_json(sunucular::ice_aktar(&oyun_klasoru()))
}

#[tauri::command]
async fn surum_liste() -> Value {
    surumler::liste().await
}

#[tauri::command]
async fn surum_yukle(id: String) -> Value {
    match oyun::surum_yukle(&id).await {
        Ok(()) => json!({ "ok": true }),
        Err(e) => {
            log(format!("HATA: {e}"));
            json!({ "ok": false, "hata": e })
        }
    }
}

#[tauri::command]
fn surum_sil(id: String) -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Önce devam eden işlem bitsin." });
    }
    match surumler::sil(&id) {
        Ok(()) => json!({ "ok": true }),
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

/* =========================================================
Performans
========================================================= */
#[tauri::command]
async fn sistem_tara() -> Value {
    performans::sistem_tara().await
}

#[tauri::command]
fn cekirdek_bilgi() -> Value {
    cekirdek::bilgi()
}

#[tauri::command]
fn oyun_secenegi_yaz(anahtar: String, deger: String) -> Value {
    performans::secenek_yaz(&anahtar, &deger)
}

#[tauri::command]
fn performans_gecmisi() -> Value {
    otoayar::gecmis()
}

#[tauri::command]
fn otomatik_geri_al(tur: String, eski: Value) -> Value {
    otoayar::geri_al(&tur, &eski)
}

#[tauri::command]
async fn performans_uygula(seviye: String) -> Value {
    performans::uygula(&seviye).await
}

/* =========================================================
KCZ Client, profil kodu, yedekler
========================================================= */
#[tauri::command]
fn istemci_bilgi() -> Value {
    json!({ "surumler": istemci::desteklenen_surumler(), "isletim": ortak::os_adi() })
}

#[tauri::command]
fn profil_kodu(id: String) -> Value {
    match profil::kod_olustur(&id) {
        Ok(kod) => json!({ "ok": true, "kod": kod }),
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

/* ---------- Mod paketleri (Modrinth .mrpack, profil olarak kurulur) ---------- */
#[tauri::command]
async fn modpaket_ara(o: Value) -> Value {
    sonuc_json(
        modpaket::ara(
            o["sorgu"].as_str().unwrap_or(""),
            o["sira"].as_str().unwrap_or("relevance"),
            o["sayfa"].as_u64().unwrap_or(0),
        )
        .await,
    )
}

#[tauri::command]
async fn modpaket_kur(proje: String, mc: Option<String>) -> Value {
    sonuc_json(modpaket::kur(&proje, mc.as_deref()).await)
}

#[tauri::command]
fn modpaket_sil(id: String) -> Value {
    sonuc_json(modpaket::sil(&id))
}

#[tauri::command]
async fn modpaket_guncellemeler() -> Value {
    modpaket::guncellemeler().await
}

#[tauri::command]
fn profil_kod_ekle(kod: String) -> Value {
    match profil::ice_aktar(&kod) {
        Ok(v) => v,
        Err(e) => json!({ "ok": false, "hata": e }),
    }
}

#[tauri::command]
fn yedek_klasor_ac(app: AppHandle) {
    let _ = app.opener().open_path(yedek::klasor().display().to_string(), None::<&str>);
}

/* =========================================================
Sistem tepsisi
========================================================= */
fn pencereyi_goster(app: &AppHandle) {
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.unminimize();
        let _ = w.show();
        let _ = w.set_focus();
    } else if UYUYOR.load(std::sync::atomic::Ordering::SeqCst) {
        // Oyun açıkken tepsiden açıldı: arayüz "oyun açık" durumunda gelsin
        if oyun::mesgul_mu() {
            *SON_DURUM.lock().unwrap() = Some(json!({ "tur": "acik", "surum": "", "sessiz": true }));
        }
        uyandir(app);
    }
}

/// Oyunun içinden (Esc menüsü > Launcher): launcher penceresini göster, uyuyorsa uyandır
pub fn launcher_goster() {
    if let Some(app) = UYGULAMA.get() {
        pencereyi_goster(app);
    }
}

/// Oyunun içinden (KCZ Menü > Performans) "Oyun açılınca launcher" seçimi: kaydet ve hemen uygula.
/// acik: görünür kalır (uyuyorsa arka planda geri açılır) · kucult: görev çubuğuna · kapat: uyur
pub fn oyun_acilinca_ayarla(deger: &str) {
    let (uyu, gizle) = match deger {
        "kapat" => (true, false),
        "kucult" => (false, true),
        "acik" => (false, false),
        _ => return,
    };
    ayarlar::kaydet(&json!({ "launcherUyusun": uyu, "oyunAcilincaGizle": gizle }));
    gonder("ayarlar-yenile", json!({}));
    log(format!("Oyun açılınca launcher: {deger} (oyunun içinden)"));
    if !oyun::mesgul_mu() {
        return;
    }
    let a = ayarlar::getir();
    if uyu && !(a.istemci.yakin_ses && cfg!(not(target_os = "linux"))) {
        *SON_DURUM.lock().unwrap() = Some(json!({ "tur": "acik", "surum": "", "sessiz": true }));
        uyut();
    } else if uyu || gizle {
        // Sesli sohbet launcher'ın içinde çalışıyorsa kapatılmaz, sadece küçülür
        if let Some(w) = ana_pencere() {
            let _ = w.minimize();
        }
    } else if UYUYOR.load(std::sync::atomic::Ordering::SeqCst) {
        // Açık kalsın: uyuyorsa oyunu bölmeden arka planda geri aç (tepsiden ya da "Launcher'ı aç" ile görünür)
        *SON_DURUM.lock().unwrap() = Some(json!({ "tur": "acik", "surum": "", "sessiz": true }));
        sessizce_uyandir();
    }
}

/// Ana pencerenin olayları (boyut, odak, kapatma). Uyanınca yeniden kurulur.
fn pencere_olaylari(w: &tauri::WebviewWindow) {
    let w2 = w.clone();
    w.on_window_event(move |e| match e {
        WindowEvent::Resized(boyut) => {
            if let Ok(f) = w2.scale_factor() {
                let l = boyut.to_logical::<f64>(f);
                let en = l.width - kibrit_payi();
                if en >= 900.0 && l.height >= 500.0 {
                    *PENCERE_BOYUTU.lock().unwrap() = Some((en.round() as u32, l.height.round() as u32));
                }
            }
        }
        // Pencereye geri dönüldüğünde: son denetimden 5 dk geçtiyse sessizce bak
        WindowEvent::Focused(true) => {
            tauri::async_runtime::spawn(guncelleme_gerekirse(w2.app_handle().clone(), 5 * 60));
        }
        WindowEvent::CloseRequested { api, .. } => {
            pencere_boyutunu_kaydet();
            // Ayar açıksa ve tepsi kurulduysa: kapatma yerine saatin yanına küçül
            if ayarlar::getir().tepsiye_kucult && TEPSI_VAR.load(std::sync::atomic::Ordering::SeqCst) {
                api.prevent_close();
                let _ = w2.hide();
            } else {
                sure::bitir();
            }
        }
        _ => {}
    });
}

fn pencere_boyutunu_kaydet() {
    let b = *PENCERE_BOYUTU.lock().unwrap();
    if let Some((w, h)) = b {
        ayarlar::kaydet(&json!({ "pencere": { "w": w, "h": h } }));
    }
}

fn tamamen_kapat(app: &AppHandle) {
    pencere_boyutunu_kaydet();
    sure::bitir();
    app.exit(0);
}

fn tepsi_kur(app: &tauri::App) -> tauri::Result<()> {
    use tauri::menu::{Menu, MenuItem, PredefinedMenuItem};
    use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
    let ac = MenuItem::with_id(app, "ac", "KCZ Launcher'ı aç", true, None::<&str>)?;
    let oyna = MenuItem::with_id(app, "oyna", "Oyna", true, None::<&str>)?;
    let ayrac = PredefinedMenuItem::separator(app)?;
    let cik = MenuItem::with_id(app, "cik", "Çıkış", true, None::<&str>)?;
    let menu = Menu::with_items(app, &[&ac, &oyna, &ayrac, &cik])?;
    let mut b = TrayIconBuilder::with_id("kcz")
        .tooltip("KCZ Launcher")
        .menu(&menu)
        .show_menu_on_left_click(false)
        .on_menu_event(|app, olay| match olay.id.as_ref() {
            "ac" => pencereyi_goster(app),
            "oyna" => {
                pencereyi_goster(app);
                let _ = app.emit("tepsi-oyna", ());
            }
            "cik" => tamamen_kapat(app),
            _ => {}
        })
        .on_tray_icon_event(|tepsi, olay| {
            if let TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            } = olay
            {
                pencereyi_goster(tepsi.app_handle());
            }
        });
    if let Some(ikon) = app.default_window_icon() {
        b = b.icon(ikon.clone());
    }
    b.build(app)?;
    Ok(())
}

/* =========================================================
OYNA
========================================================= */
#[tauri::command]
async fn oyun_baslat(hedef_sunucu: Option<String>, surum: Option<String>, profil_id: Option<String>, modsuz: Option<bool>) -> Value {
    if oyun::mesgul_mu() {
        return json!({ "ok": false, "hata": "Şu an başka bir işlem sürüyor." });
    }
    // Microsoft anahtarı eskiyse yenilenir (en fazla ~1 dk); bu sırada düğmede ne yapıldığı görünsün
    if hesap::yenileme_gerekli() {
        surumler::ilerleme(&ayarlar::getir().mc_surum, 0, "Microsoft hesabı doğrulanıyor…");
    }
    let Some(yetki) = hesap::yetki().await else {
        return json!({ "ok": false, "hata": "Önce Microsoft hesabınla giriş yapmalısın." });
    };
    let a = ayarlar::getir();
    let hedef = hedef_sunucu.filter(|h| !h.trim().is_empty());
    // Kayıtlı profil seçildiyse o profilin sürümü, yükleyicisi ve modları
    let pr = profil_id.as_ref().and_then(|id| a.profiller.iter().find(|x| &x.id == id).cloned());
    let sp = match &pr {
        Some(p) => Some((p.surum.clone(), p.yukleyici.clone())),
        None => hedef
            .as_ref()
            .and_then(|h| a.sunucu_profilleri.get(h))
            .map(|s| (s.surum.clone(), s.yukleyici.clone())),
    };
    let mod_anahtari = match (&pr, &sp) {
        (Some(p), _) => Some(format!("profil:{}", p.id)),
        (None, Some(_)) => hedef.clone(),
        _ => None,
    };
    let mut acilis = a.clone();
    acilis.ram = ayarlar::etkin_ram(&acilis);
    if let Some((s, y)) = &sp {
        acilis.mc_surum = s.clone();
        acilis.yukleyici = y.clone();
    } else if let Some(s) = surum.as_ref().filter(|s| ayarlar::surum_gecerli(s)) {
        acilis.mc_surum = s.clone();
    }
    *SON_ACILIS.lock().unwrap() = Some(json!({
        "mc": acilis.mc_surum, "yukleyici": acilis.yukleyici, "sunucu": mod_anahtari,
        "hedefSunucu": hedef, "surum": surum, "profilId": profil_id
    }));
    kayit_temizle();
    // KCZ AFK aynı hesapla aynı sunucudaysa önce o durur (sunucu ikisinden birini atar). Başka sunucuda ya da
    // başka hesapla AFK sürerken oyun açılabilir, AFK devam eder.
    let hedef_gercek = if pr.is_some() { None } else { hedef.clone() };
    if hedef_gercek.is_some() {
        surumler::ilerleme(&acilis.mc_surum, 0, "Aynı sunucudaki KCZ AFK kontrol ediliyor…");
        afk::cakisani_durdur(hedef_gercek.as_deref(), &yetki.uuid).await;
    }
    let sonuc = oyun::baslat(oyun::Acilis {
        ayarlar: acilis,
        hedef_sunucu: hedef_gercek,
        mod_sunucusu: mod_anahtari,
        yetki,
        modsuz: modsuz.unwrap_or(false),
        ek: false,
    })
    .await;
    match sonuc {
        Ok(()) => json!({ "ok": true }),
        Err(e) => {
            log(format!("HATA: {e}"));
            json!({ "ok": false, "hata": e })
        }
    }
}

/// "+ Bir oyun daha aç": oyun açıkken seçilen hesapla (aynı hesap da olur) aynı profilden bir oyun daha.
/// Launcher'ın açık hesabı değişmez.
#[tauri::command]
async fn ek_oyun_ac(uuid: String) -> Value {
    if oyun::acik_oyun_sayisi() == 0 {
        return json!({ "ok": false, "hata": "Açık oyun yok; Oyna ile aç." });
    }
    let yetki = match hesap::hesap_yetkisi(&uuid).await {
        Ok(o) => o,
        Err(e) => return json!({ "ok": false, "hata": e }),
    };
    let Some(s) = oyun::ek_oyun_sablonu(&yetki.uuid) else {
        return json!({ "ok": false, "hata": "Açık oyun kalmadı; Oyna ile aç." });
    };
    afk::cakisani_durdur(s.hedef_sunucu.as_deref(), &yetki.uuid).await;
    let sonuc = oyun::baslat(oyun::Acilis {
        ayarlar: s.ayarlar,
        hedef_sunucu: s.hedef_sunucu,
        mod_sunucusu: s.mod_sunucusu,
        yetki,
        modsuz: s.modsuz,
        ek: true,
    })
    .await;
    match sonuc {
        Ok(()) => json!({ "ok": true }),
        Err(e) => {
            log(format!("HATA (bir oyun daha): {e}"));
            json!({ "ok": false, "hata": e })
        }
    }
}

#[tauri::command]
fn oyun_klasor_ac(app: AppHandle) {
    let _ = app.opener().open_path(oyun_klasoru().display().to_string(), None::<&str>);
}

/* =========================================================
Başlangıç
========================================================= */
static PENCERE_BOYUTU: LazyLock<Mutex<Option<(u32, u32)>>> = LazyLock::new(|| Mutex::new(None));
static TEPSI_VAR: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, argv, _| {
            // Masaüstü kısayolu: launcher açıkken tıklandıysa sunucuya bağlan, pencereyi gösterme
            // Sitedeki "Launcher ile giriş": öne gel ve sor
            if site_giris::argumandan(&argv) {
                pencereyi_goster(app);
                site_giris::ilet(app);
                return;
            }
            match kisayol::argumandan(&argv) {
                Some(adres) => kisayol::ilet(adres),
                None => pencereyi_goster(app),
            }
        }))
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_clipboard_manager::init())
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .setup(|app| {
            let _ = UYGULAMA.set(app.handle().clone());
            ayarlar::yukle();
            // Launcher boştayken oyun dosyalarını önceden hazırla
            isit::baslat();
            // Önceki oyun sırasında launcher kapandıysa güç planını geri al
            std::thread::spawn(performans::guc_plani_geri);
            // Güncellemede adı değiştirilen eski exe'leri sil (kurulum-kancalari.nsh; hâlâ kilitliyse sonra)
            std::thread::spawn(eski_exeleri_sil);
            // Geçmiş kaydı açıksa (Yüksek seviyede varsayılan) kayıt aracını önceden indir
            klip::baslangic();
            // Galeri › Klipler düzenleme önizlemesi: oynatıcı sadece klip klasörünü okuyabilir
            let _ = app.asset_protocol_scope().allow_directory(klip::klip_klasoru(), false);
            sunucular::izle();
            // Masaüstü kısayoluyla açıldıysa pencere gösterilmez; arayüz oyunu doğrudan başlatır
            let kisayoldan = kisayol::argumandan(&std::env::args().collect::<Vec<_>>());
            if site_giris::argumandan(&std::env::args().collect::<Vec<_>>()) {
                site_giris::beklet();
            }
            std::thread::spawn(site_giris::kaydet);
            let ilk = match ana_pencere_kur(app.handle()) {
                Ok(w) => Some(w),
                Err(e) => {
                    log(format!("Launcher penceresi açılamadı: {e}"));
                    None
                }
            };
            if let Some(w) = ilk {
                let p = ayarlar::getir().pencere;
                let _ = w.set_size(tauri::LogicalSize::new(p.w as f64 + kibrit_payi(), p.h as f64));
                let _ = w.center();
                match kisayoldan {
                    Some(adres) => kisayol::beklet(adres),
                    None => {
                        let _ = w.show();
                    }
                }
                pencere_olaylari(&w);
            }
            match tepsi_kur(app) {
                Ok(()) => TEPSI_VAR.store(true, std::sync::atomic::Ordering::SeqCst),
                Err(e) => log(format!("Sistem tepsisi kurulamadı: {e}")),
            }
            sunucu::sayimi_baslat();
            // Önceki oturumdan kalan KCZ AFK hâlâ çalışıyorsa izlemeye devam et
            afk::baslangic();
            // KCZ Optimizasyon: oyuncu beklemesin diye arka planda önceden hazırla
            tauri::async_runtime::spawn(async {
                tokio::time::sleep(std::time::Duration::from_secs(8)).await;
                performans::onceden_hazirla().await;
            });
            // Güncelleme: açılıştan 4 sn sonra, sonra 10 dakikada bir (odakla yapılan denetim
            // sayacı sıfırladıysa o tur atlanır). Her denetim ~1 KB'lık tek bir istek.
            let h = app.handle().clone();
            tauri::async_runtime::spawn(async move {
                tokio::time::sleep(std::time::Duration::from_secs(4)).await;
                guncelleme_bak(h.clone()).await;
                loop {
                    tokio::time::sleep(std::time::Duration::from_secs(60)).await;
                    // Oyun açıkken de denetlenir (tek küçük istek); kurulum oyun kapanınca yapılır
                    guncelleme_gerekirse(h.clone(), 10 * 60).await;
                }
            });
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            ayarlar_getir,
            ayarlar_kaydet,
            hesap_durum,
            hesap_cevrimdisi_giris,
            hesap_pencere_giris,
            hesap_tarayici_baslat,
            edge_ac,
            hesap_tarayici_iptal,
            hesap_cikis,
            hesap_listesi,
            hesap_gec,
            hesap_unut,
            skin_liste,
            kafa_dokusu,
            skin_isim_ekle,
            skin_dosya_ekle,
            skin_kaldir,
            skin_giy,
            pelerin_liste,
            skin_gizle,
            skin_gizlenenleri_geri,
            skin_yenile,
            pelerin_tak,
            sure_hafta,
            dis_ac,
            guncelleme_durum,
            guncelleme_denetle,
            sunucu::sunucu_bagli,
            sunucu::oneri_gonder,
            sunucu::arkadas_durumlari,
            kisayol::kisayol_bekleyen,
            site_giris::site_giris_bekleyen,
            kisayol::kisayol_olustur,
            sunucu::arkadas_ekle,
            sunucu::arkadas_sil,
            sunucu::kimlik_kodu,
            sunucu::google_acik,
            sunucu::hesap_google_baslat,
            sunucu::site_kodu,
            sunucu::arkadas_istek_gonder,
            sunucu::arkadas_listesi,
            sunucu::arkadas_istek_yanit,
            sunucu::arkadas_cikar,
            sunucu::mesaj_gonder,
            sunucu::mesajlari_al,
            sunucu::profil_al,
            sunucu::profil_kaydet,
            sunucu::davet_gonder,
            sunucu::davetleri_al,
            sunucu::sosyal,
            sunucu::grup_ses,
            sunucu::ses_katil,
            sunucu::ses_ayril,
            sunucu::ses_sinyal_gonder,
            sunucu::ses_sinyalleri_al,
            sunucu::ses_durum_yaz,
            sunucu::ses_ice,
            foto::foto_gonder,
            foto::foto_al,
            sunucu::duyurular,
            sunucu::surum_notlari,
            sunucu::yonetici_duyurular,
            sunucu::yonetici_duyuru_ekle,
            sunucu::yonetici_duyuru_sil,
            sunucu::yonetici_oneri_kaydi,
            cokme::cokme_bildir,
            goruntu::ekran_goruntuleri,
            goruntu::ekran_goruntusu_oku,
            goruntu::ekran_goruntusu_kopyala,
            goruntu::ekran_goruntusu_sil,
            goruntu::ekran_goruntusu_klasor,
            goruntu::profil_karti_kaydet,
            klip::klip_durum,
            klip::klip_hazirla,
            klip::klip_kaydet,
            klip::klipler,
            klip::klip_resim,
            klip::klip_sil,
            klip::klip_oynat,
            klip::klip_klasor,
            klip::klip_editorde_ac,
            klip::klip_mikrofonlar,
            klip_duzen::klip_duzenle,
            klip_duzen::klip_duzen_iptal,
            klip_duzen::klip_yol,
            klip_duzen::klip_panoya,
            klip::editor_kod_ac,
            sifre::sifre_listesi,
            sifre::sifre_ekle,
            sifre::sifre_goster,
            sifre::sifre_sil,
            sifre::sifre_hepsini_sil,
            simge::pencere_simgesi,
            cokme::cokme_raporu_ac,
            cokme::cokme_modu_kapat,
            cokme::kapali_modlar_liste,
            cokme::kapali_mod_ac,
            sunucu::yonetici_kod_iste,
            sunucu::yonetici_kod_dogrula,
            sunucu::yonetici_durum,
            sunucu::yonetici_cikis,
            sunucu::yonetici_istatistik,
            sunucu::yonetici_oneriler,
            sunucu::yonetici_oneri_durum,
            sunucu::yonetici_listesi,
            sunucu::yonetici_davet,
            sunucu::yonetici_kaldir,
            sunucu::yonetici_surumler,
            sunucu::yonetici_surum_yayinla,
            sunucu::yonetici_beta_ekle,
            sunucu::yonetici_beta_sil,
            sunucu::yonetici_id_ver,
            guncelleme_indir,
            guncelleme_kur,
            mod_ara,
            modpaket_ara,
            modpaket_kur,
            modpaket_sil,
            modpaket_guncellemeler,
            mod_sunucu_sayilari,
            mod_yukle,
            mod_liste,
            mod_guncellemeler,
            mod_guncelle,
            oyunu_onar,
            oyun_ayarlarini_sifirla,
            mod_eksikleri_kur,
            oyun_son_acilis,
            mod_ac_kapat,
            mod_sil,
            mod_klasor,
            config_liste,
            config_oku,
            config_yaz,
            config_klasor,
            sunucu_liste,
            sunucu_sorgula,
            sunucu_ekle,
            sunucu_sil,
            sunucu_dis_sayisi,
            sunucu_ice_aktar,
            surum_liste,
            surum_yukle,
            surum_sil,
            oyun_baslat,
            ek_oyun_ac,
            oyun_klasor_ac,
            sistem_tara,
            performans_uygula,
            performans_gecmisi,
            otomatik_geri_al,
            cekirdek_bilgi,
            oyun_secenegi_yaz,
            istemci_bilgi,
            profil_kodu,
            profil_kod_ekle,
            yedek_klasor_ac,
            afk::afk_bilgi,
            afk::afk_kur,
            afk::afk_baslat,
            afk::afk_durdur,
            afk::afk_sohbet,
            afk::afk_ayar,
            afk::afk_discord,
            afk::afk_ekle,
            afk::afk_kaldir,
            afk::afk_sifre,
            afk::afk_eylem
        ])
        .build(tauri::generate_context!())
        .expect("KCZ Launcher başlatılamadı")
        .run(|_, olay| {
            // Uyurken pencere kalmıyor: Tauri bunu "çıkış" sanmasın
            if let tauri::RunEvent::ExitRequested { api, code: None, .. } = olay {
                if UYUYOR.load(std::sync::atomic::Ordering::SeqCst) {
                    api.prevent_exit();
                }
            }
        });
}
