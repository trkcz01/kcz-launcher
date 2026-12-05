// Çökme yakalayıcı: oyun hatayla kapanınca kaydı ve çökme raporunu okur,
// sebebi Türkçe anlatır ve "Hatayı bildir" için kaydı hazır tutar.
use crate::ortak::*;
use serde_json::{json, Value};
use std::sync::{LazyLock, Mutex};
use std::time::{Duration, SystemTime};

/// Son çökmenin kaydı (bildirilmek üzere)
static SON_KAYIT: LazyLock<Mutex<Option<String>>> = LazyLock::new(|| Mutex::new(None));

/// Son 3 dakikada yazılmış en yeni çökme raporu
fn son_cokme_raporu() -> Option<(String, String)> {
    let klasor = son_oyun_klasoru().join("crash-reports");
    let simdi = SystemTime::now();
    let mut en_yeni: Option<(SystemTime, std::path::PathBuf)> = None;
    for g in std::fs::read_dir(&klasor).ok()?.flatten() {
        let yol = g.path();
        if yol.extension().and_then(|x| x.to_str()) != Some("txt") {
            continue;
        }
        let Ok(z) = g.metadata().and_then(|m| m.modified()) else { continue };
        if simdi.duration_since(z).unwrap_or(Duration::MAX) > Duration::from_secs(180) {
            continue;
        }
        if en_yeni.as_ref().map(|(e, _)| z > *e).unwrap_or(true) {
            en_yeni = Some((z, yol));
        }
    }
    let (_, yol) = en_yeni?;
    let ad = yol.file_name()?.to_string_lossy().to_string();
    Some((ad, std::fs::read_to_string(&yol).ok()?))
}

/// "Suspected Mods: Sodium (sodium), Fabric Loader (fabricloader)" satırından modları çıkarır
fn supheli_modlar(rapor: &str) -> Vec<String> {
    let Some(s) = rapor.lines().find(|x| x.trim_start().starts_with("Suspected Mod")) else {
        return vec![];
    };
    let liste = s.split_once(':').map(|x| x.1).unwrap_or("").trim();
    if liste.is_empty() || liste.eq_ignore_ascii_case("none") || liste.contains("Unknown") {
        return vec![];
    }
    liste
        .split(", ")
        .map(|x| x.trim().to_string())
        .filter(|x| !x.is_empty() && !x.contains("fabricloader") && !x.contains("(minecraft)") && !x.contains("(java)"))
        .take(4)
        .collect()
}

/// Kayıttaki "... mixin ... from mod XYZ" gibi ifadelerden mod kimliği
fn mixin_modu(metin: &str) -> Option<String> {
    static R: LazyLock<regex::Regex> = LazyLock::new(|| {
        regex::Regex::new(r"(?:from mod|mod ID|owned by mod|\[mod) ['\x22]?([a-z0-9_\-]{2,})").unwrap()
    });
    R.captures(metin).map(|c| c[1].to_string())
}

/* ---------- Suçlu modu bulma ---------- */

/// Suçlu sayılmayacak mod kimlikleri (oyunun ve mod yükleyicinin kendisi, Fabric API parçaları)
fn temel_kimlik_mi(id: &str) -> bool {
    matches!(id, "minecraft" | "java" | "fabricloader" | "fabric" | "mixinextras" | "quilt_loader")
        || id.starts_with("fabric-")
        || id.starts_with("fabric_")
        || id.starts_with("quilted_fabric_api")
}

/// Yığın izinde mod sayılmayacak paketler (Java, Minecraft, Fabric, kütüphaneler)
fn temel_paket_mi(sinif: &str) -> bool {
    const ON_EKLER: [&str; 22] = [
        "java.", "javax.", "jdk.", "sun.", "com.sun.", "net.minecraft.", "com.mojang.", "net.fabricmc.",
        "org.spongepowered.", "org.lwjgl.", "it.unimi.", "com.google.", "io.netty.", "org.slf4j.", "org.apache.",
        "kotlin.", "scala.", "org.objectweb.", "com.llamalad7.", "org.joml.", "oshi.", "com.github.benmanes.",
    ];
    ON_EKLER.iter().any(|o| sinif.starts_with(o))
}

/// Son 3 dakikada Java'nın bıraktığı yerel çökme dosyası (hs_err_pid*.log): sürücü ya da yerel kod çökmesi
fn son_hs_err() -> Option<String> {
    let simdi = SystemTime::now();
    let mut en_yeni: Option<(SystemTime, std::path::PathBuf)> = None;
    for g in std::fs::read_dir(son_oyun_klasoru()).ok()?.flatten() {
        let ad = g.file_name().to_string_lossy().to_string();
        if !(ad.starts_with("hs_err_pid") && ad.ends_with(".log")) {
            continue;
        }
        let Ok(z) = g.metadata().and_then(|m| m.modified()) else { continue };
        if simdi.duration_since(z).unwrap_or(Duration::MAX) > Duration::from_secs(180) {
            continue;
        }
        if en_yeni.as_ref().map(|(e, _)| z > *e).unwrap_or(true) {
            en_yeni = Some((z, g.path()));
        }
    }
    let metin = std::fs::read(en_yeni?.1).ok()?;
    Some(String::from_utf8_lossy(&metin[..metin.len().min(400_000)]).to_string())
}

/// hs_err dosyasında çöken yer bir ekran kartı sürücüsüyse adı
fn surucu_coktu(hs: &str) -> Option<&'static str> {
    let i = hs.find("Problematic frame:")?;
    let satir = hs[i..].lines().nth(1).unwrap_or("").to_lowercase();
    if satir.contains("nvoglv") || satir.contains("nvwgf") || satir.contains("nvd3d") {
        Some("NVIDIA")
    } else if satir.contains("atio6") || satir.contains("atig6") || satir.contains("amdxc") || satir.contains("atiumd") {
        Some("AMD")
    } else if satir.contains("ig9icd") || satir.contains("ig7icd") || satir.contains("igxelpicd") || satir.contains("igc64") {
        Some("Intel")
    } else {
        None
    }
}

/// Metinden aday mod kimlikleri ve yığın izindeki (mod olabilecek) sınıflar, önem sırasıyla
fn adaylar(rapor: &str, hepsi: &str, hs: &str) -> (Vec<String>, Vec<String>) {
    static PARANTEZ: LazyLock<regex::Regex> = LazyLock::new(|| regex::Regex::new(r"\(([a-z0-9_\-]{2,})\)\s*$").unwrap());
    // Fabric mixin'i: yığındaki işleyici adlarında mod kimliği geçer (handler$zza000$sodium$onRender)
    static ISLEYICI: LazyLock<regex::Regex> = LazyLock::new(|| regex::Regex::new(r"\$[a-z]{3}\d{3}\$([a-z0-9_]{2,})\$").unwrap());
    static YIGIN: LazyLock<regex::Regex> = LazyLock::new(|| {
        regex::Regex::new(r"(?m)^\s*at (?:[\w.\-]+//)?([A-Za-z_][\w$]*(?:\.[A-Za-z_][\w$]*){2,})\.[\w$<>]+\(").unwrap()
    });
    // hs_err Java çerçeveleri: "J 1234 c2 me.foo.Bar.baz(I)V ..." / "j  me.foo.Bar.baz()V+12"
    static HS_YIGIN: LazyLock<regex::Regex> = LazyLock::new(|| {
        regex::Regex::new(r"(?m)^[Jj]\s.*?\b([A-Za-z_][\w$]*(?:\.[A-Za-z_][\w$]*){2,})\.[\w$<>]+\(").unwrap()
    });
    let mut kimlik: Vec<String> = vec![];
    let ekle = |k: String, l: &mut Vec<String>| {
        if !temel_kimlik_mi(&k) && !l.contains(&k) {
            l.push(k);
        }
    };
    for s in supheli_modlar(rapor) {
        if let Some(c) = PARANTEZ.captures(&s) {
            ekle(c[1].to_string(), &mut kimlik);
        }
    }
    if let Some(m) = mixin_modu(hepsi) {
        ekle(m, &mut kimlik);
    }
    for c in ISLEYICI.captures_iter(hepsi).take(20) {
        ekle(c[1].to_string(), &mut kimlik);
    }
    let mut siniflar: Vec<String> = vec![];
    for c in YIGIN.captures_iter(hepsi).chain(HS_YIGIN.captures_iter(hs)) {
        let s = c[1].split('$').next().unwrap_or("").to_string();
        if !temel_paket_mi(&s) && !siniflar.contains(&s) {
            siniflar.push(s);
        }
        if siniflar.len() >= 12 {
            break;
        }
    }
    (kimlik, siniflar)
}

/// Çökmeye sebep olan mod
struct Suclu {
    id: String,
    ad: String,
    dosya: String,
    kaynak: Option<crate::uyum::Kaynak>,
}

/// Aday kimlikleri ve sınıfları oyuna konan jar'larla eşleştirir. Önce kimlik (rapor bunu söylüyorsa en
/// güvenilir), sonra yığın izindeki sınıfı içeren jar.
fn suclu_bul(kimlikler: &[String], siniflar: &[String]) -> Option<Suclu> {
    let mut jarlar: Vec<(String, std::path::PathBuf, Option<crate::uyum::Kaynak>)> = crate::modlar::SON_ESITLEME
        .lock()
        .unwrap()
        .iter()
        .map(|(a, y, k)| (a.clone(), y.clone(), Some(*k)))
        .collect();
    // Launcher yeniden açıldıysa liste boş olabilir: oyunun mods klasörüne bak
    if jarlar.is_empty() {
        if let Ok(d) = std::fs::read_dir(son_oyun_klasoru().join("mods")) {
            for e in d.flatten() {
                let ad = e.file_name().to_string_lossy().to_string();
                if ad.to_lowercase().ends_with(".jar") {
                    jarlar.push((ad, e.path(), None));
                }
            }
        }
    }
    let bilgiler: Vec<Option<crate::uyum::ModBilgi>> = jarlar.iter().map(|(_, y, _)| crate::uyum::oku(y)).collect();
    let sonuc = |i: usize| -> Option<Suclu> {
        let b = bilgiler[i].as_ref()?;
        Some(Suclu { id: b.id.clone(), ad: b.ad.clone(), dosya: jarlar[i].0.clone(), kaynak: jarlar[i].2 })
    };
    for k in kimlikler {
        if let Some(i) = bilgiler
            .iter()
            .position(|b| b.as_ref().is_some_and(|b| &b.id == k || b.saglar.contains(k)))
        {
            return sonuc(i);
        }
    }
    if siniflar.is_empty() {
        return None;
    }
    let yollar: Vec<String> = siniflar.iter().map(|s| format!("{}.class", s.replace('.', "/"))).collect();
    // Yığında en üstteki sınıf önce: her jar bir kez açılır, en iyi sıradaki eşleşme seçilir
    let mut en_iyi: Option<(usize, usize)> = None;
    for (i, (_, yol, _)) in jarlar.iter().enumerate() {
        let Some(b) = bilgiler[i].as_ref() else { continue };
        if temel_kimlik_mi(&b.id) {
            continue;
        }
        let Ok(f) = std::fs::File::open(yol) else { continue };
        let Ok(mut z) = zip::ZipArchive::new(f) else { continue };
        for (sira, y) in yollar.iter().enumerate() {
            if en_iyi.is_some_and(|(s, _)| s <= sira) {
                break;
            }
            if z.by_name(y).is_ok() {
                en_iyi = Some((sira, i));
                break;
            }
        }
    }
    en_iyi.and_then(|(_, i)| sonuc(i))
}

/// İlk anlamlı hata satırı (Caused by / Exception)
fn ilk_hata(metin: &str) -> Option<String> {
    let mut son: Option<&str> = None;
    for s in metin.lines() {
        let t = s.trim();
        if t.starts_with("Caused by:") {
            son = Some(t);
        } else if son.is_none() && (t.contains("Exception:") || t.contains("Error:")) && !t.starts_with("at ") {
            son = Some(t);
        }
    }
    son.map(|x| x.chars().take(220).collect())
}

/// Oyun hatayla kapandığında çağrılır. Bir şey bulunamazsa genel bir açıklama döner.
pub fn incele(kod: i32) -> Value {
    let kayit = kayit_metni();
    let rapor = son_cokme_raporu();
    let rapor_metni = rapor.as_ref().map(|x| x.1.as_str()).unwrap_or("");
    let hs = son_hs_err().unwrap_or_default();
    let hepsi = format!("{kayit}\n{rapor_metni}");
    let h = hepsi.as_str();
    let (kimlikler, siniflar) = adaylar(rapor_metni, h, &hs);
    let suclu = suclu_bul(&kimlikler, &siniflar);
    let surucu = surucu_coktu(&hs);
    // Pencerede "Şu mod çökertti, kapatayım mı?" gösterilsin mi (bellek, Java, sürücü gibi sebeplerde değil)
    let mut mod_goster = false;
    let bizim = suclu.as_ref().is_some_and(|s| s.id == "kcz-client");

    let (baslik, aciklama, oneri): (String, String, String) = if h.contains("OutOfMemoryError") || h.contains("Java heap space") {
        (
            "Bellek yetmedi".into(),
            "Oyuna ayrılan bellek (RAM) doldu.".into(),
            "Ayarlar > Oyun'dan belleği artır. Çok mod varsa birkaçını kapat.".into(),
        )
    } else if h.contains("UnsupportedClassVersionError") || h.contains("compiled by a more recent version of the Java") {
        (
            "Java sürümü uygun değil".into(),
            "Bir mod, launcher'ın kullandığı Java'dan daha yenisini istiyor.".into(),
            "Modun bu Minecraft sürümüne uygun olanını kur ya da modu kapat.".into(),
        )
    } else if h.contains("Mixin apply failed") || h.contains("MixinApplyError") || h.contains("InvalidMixinException") || h.contains("InjectionError") {
        mod_goster = true;
        let m = suclu
            .as_ref()
            .map(|s| format!("\"{}\" modu", s.ad))
            .or_else(|| mixin_modu(h).map(|x| format!("\"{x}\" modu")))
            .unwrap_or_else(|| "Bir mod".into());
        (
            "Mod bu sürümle uyumsuz".into(),
            format!("{m} bu Minecraft sürümüyle çalışmıyor."),
            "Modlar sayfasından o modu kapat ya da güncelle, sonra tekrar dene.".into(),
        )
    } else if h.contains("Found duplicate mod") || h.contains("Duplicate mod") || h.contains("duplicate mods") {
        (
            "Aynı mod iki kez kurulu".into(),
            "Modlar klasöründe aynı modun iki farklı dosyası var.".into(),
            "Modlar sayfasında aynı adlı modlardan birini sil.".into(),
        )
    } else if h.contains("Incompatible mod set") || h.contains("Incompatible mods found") || h.contains("but only the wrong version is present") {
        (
            "Modların sürümleri birbirini tutmuyor".into(),
            "Bir mod, başka bir modun farklı sürümünü istiyor.".into(),
            "Modlar sayfasında modları güncelle. Düzelmezse son kurduğun modu kapat.".into(),
        )
    } else if h.contains("GLFW error") || h.contains("Pixel format not accelerated") || h.contains("WGL: The driver does not appear to support OpenGL") || (h.contains("OpenGL") && h.contains("not supported")) {
        (
            "Ekran kartı sürücüsü sorunu".into(),
            "Ekran kartı sürücüsü oyunun istediği grafik özelliğini veremedi.".into(),
            "Ekran kartı sürücünü güncelle (NVIDIA / AMD / Intel sitesinden). Dizüstündeysen Ayarlar'dan \"Güçlü ekran kartı\"nı aç.".into(),
        )
    } else if let Some(marka) = surucu {
        (
            "Ekran kartı sürücüsü çöktü".into(),
            format!("Oyun {marka} ekran kartı sürücüsünün içinde kapandı."),
            format!("{marka} sürücünü güncelle (üreticinin sitesinden). Shader açıksa kapatıp dene."),
        )
    } else if h.contains("EXCEPTION_ACCESS_VIOLATION") || h.contains("SIGSEGV") || !hs.is_empty() {
        mod_goster = suclu.is_some();
        match &suclu {
            Some(s) if !bizim => (
                format!("{} modu oyunu çökertti", s.ad),
                "Oyun aniden kapandı; çökme kaydında bu mod görünüyor.".into(),
                "Modu kapatıp oyunu tekrar açabilirsin. Sonra Modlar'dan güncelleyip yeniden açmayı dene.".into(),
            ),
            _ => (
                "Oyun aniden kapandı".into(),
                "Java ya da ekran kartı sürücüsü kendi içinde çöktü.".into(),
                "Ekran kartı sürücünü güncelle. Shader açıksa kapatıp dene.".into(),
            ),
        }
    } else if h.contains("Address already in use") || h.contains("Failed to bind to port") {
        (
            "Bağlantı noktası kullanımda".into(),
            "Açık bir dünya ya da sunucu aynı bağlantı noktasını kullanıyor.".into(),
            "Açık kalan Minecraft varsa kapat ve tekrar dene.".into(),
        )
    } else {
        let supheli = supheli_modlar(rapor_metni);
        mod_goster = true;
        if bizim {
            (
                "KCZ Client'ta bir hata oldu".into(),
                "Oyun, launcher'ın kendi modundaki bir hata yüzünden kapandı.".into(),
                "Hatayı bildir'e basarsan düzeltiriz. Bu arada Modsuz dene ile oynayabilirsin.".into(),
            )
        } else if let Some(s) = &suclu {
            (
                format!("{} modu oyunu çökertti", s.ad),
                format!("Çökme kaydı bu modu gösteriyor ({}).", s.dosya),
                "Modu kapatıp oyunu tekrar açabilirsin. Sonra Modlar'dan güncelleyip yeniden açmayı dene.".into(),
            )
        } else if !supheli.is_empty() {
            (
                "Bir mod oyunu çökertti".into(),
                format!("Şüpheli: {}", supheli.join(", ")),
                "Modlar sayfasından bu modu kapatıp tekrar dene.".into(),
            )
        } else {
            (
                "Oyun beklenmedik şekilde kapandı".into(),
                ilk_hata(h).unwrap_or_else(|| format!("Çıkış kodu: {kod}")),
                "Hatayı bildirirsen kaydı inceleyip düzeltmeye çalışırız.".into(),
            )
        }
    };

    // Bildirilecek kayıt: launcher kaydının son kısmı + çökme raporu (sınırlı boyut)
    let son_satirlar: Vec<&str> = kayit.lines().rev().take(250).collect::<Vec<_>>().into_iter().rev().collect();
    let mut gonderilecek = format!("[Çıkış kodu {kod}]\n{}", son_satirlar.join("\n"));
    if let Some((ad, r)) = &rapor {
        let kisa: String = r.chars().take(30000).collect();
        gonderilecek.push_str(&format!("\n\n===== {ad} =====\n{kisa}"));
    }
    if !hs.is_empty() {
        let kisa: String = hs.chars().take(12000).collect();
        gonderilecek.push_str(&format!("\n\n===== hs_err =====\n{kisa}"));
    }
    let kisa: String = gonderilecek.chars().rev().take(58000).collect::<Vec<_>>().into_iter().rev().collect();
    *SON_KAYIT.lock().unwrap() = Some(kisa);
    if let Some(s) = &suclu {
        log(format!("Çökme: şüpheli mod {} ({}, {})", s.ad, s.id, s.dosya));
    }

    let mod_bilgi = suclu.filter(|_| mod_goster).map(|s| {
        let kapatilabilir = s.id != "kcz-client" && s.kaynak != Some(crate::uyum::Kaynak::Cekirdek);
        json!({ "id": s.id, "ad": s.ad, "dosya": s.dosya, "kapatilabilir": kapatilabilir })
    });
    json!({
        "baslik": baslik,
        "aciklama": aciklama,
        "oneri": oneri,
        "rapor": rapor.map(|x| x.0),
        "mod": mod_bilgi,
    })
}

/* ---------- Suçlu modu kapatma ---------- */

/// Çökme penceresindeki "Kapat ve tekrar aç": oyuncunun kendi modu ".disabled" olur (Modlar > Yüklü'den
/// geri açılır); launcher'ın eklediği mod (KCZ Optimizasyon, eklenti) kapalı listesine girer (Ayarlar > Oyun).
fn modu_kapat(id: &str) -> Sonuc<Value> {
    use crate::uyum::Kaynak;
    if crate::oyun::mesgul_mu() {
        return Err("Oyun açıkken mod kapatılamaz.".into());
    }
    let liste = crate::modlar::SON_ESITLEME.lock().unwrap().clone();
    for (_, kaynak, tur) in liste {
        let Some(b) = crate::uyum::oku(&kaynak) else { continue };
        if b.id != id && !b.saglar.iter().any(|x| x == id) {
            continue;
        }
        return match tur {
            Kaynak::Cekirdek => Err("Bu, launcher'ın kendi parçası; kapatılamaz. Hatayı bildirirsen düzeltiriz.".into()),
            Kaynak::Kullanici => {
                let ad = kaynak.file_name().map(|a| a.to_string_lossy().to_string()).unwrap_or_default();
                let kapali = kaynak.with_file_name(format!("{ad}.disabled"));
                std::fs::rename(&kaynak, &kapali).h()?;
                log(format!("Çökme penceresinden kapatıldı: {} ({ad})", b.ad));
                Ok(json!({ "ad": b.ad, "nerede": "Modlar > Yüklü" }))
            }
            Kaynak::Eklenti | Kaynak::Performans => {
                let mut k = crate::modlar::kapali_modlar();
                k.insert(b.id.clone(), json!({ "ad": b.ad, "zaman": chrono::Local::now().to_rfc3339() }));
                crate::modlar::kapali_yaz(&k);
                log(format!("Çökme penceresinden kapatıldı (launcher modu): {} ({})", b.ad, b.id));
                Ok(json!({ "ad": b.ad, "nerede": "Ayarlar > Oyun" }))
            }
        };
    }
    Err("Mod bulunamadı. Modlar sayfasından kapatabilirsin.".into())
}

#[tauri::command]
pub fn cokme_modu_kapat(id: String) -> Value {
    sonuc_json(modu_kapat(&id))
}

/// Çökme yüzünden kapatılan launcher modları (Ayarlar > Oyun'da listelenir, geri açılabilir)
#[tauri::command]
pub fn kapali_modlar_liste() -> Value {
    let l: Vec<Value> = crate::modlar::kapali_modlar()
        .iter()
        .map(|(id, v)| json!({ "id": id, "ad": v["ad"].as_str().unwrap_or(id) }))
        .collect();
    json!(l)
}

#[tauri::command]
pub fn kapali_mod_ac(id: String) -> Value {
    let mut k = crate::modlar::kapali_modlar();
    let var = k.remove(&id).is_some();
    crate::modlar::kapali_yaz(&k);
    if var {
        log(format!("Kapalı mod yeniden açıldı: {id}"));
    }
    json!(var)
}

/// Son çökmeyi (kaydıyla birlikte) yönetim paneline gönderir
#[tauri::command]
pub async fn cokme_bildir(not: String, baslik: String) -> Value {
    let kayit = SON_KAYIT.lock().unwrap().clone();
    let Some(kayit) = kayit else {
        return sonuc_json::<bool>(Err("Gönderilecek çökme kaydı yok.".into()));
    };
    let metin = if not.trim().is_empty() { format!("[Çökme] {baslik}") } else { format!("[Çökme] {baslik}\n{}", not.trim()) };
    crate::sunucu::oneri_gonder_kayitli("hata", &metin, "", Some(&kayit)).await
}

#[tauri::command]
pub fn cokme_raporu_ac(app: tauri::AppHandle) -> bool {
    use tauri_plugin_opener::OpenerExt;
    let k = son_oyun_klasoru().join("crash-reports");
    let hedef = if k.exists() { k } else { son_oyun_klasoru().join("logs") };
    app.opener().open_path(hedef.to_string_lossy().to_string(), None::<&str>).is_ok()
}
