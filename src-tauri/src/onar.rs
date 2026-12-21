// "Onar": oyun açılmıyor ya da çöküyorsa tek tıkla güvenli onarımlar. Sırayla:
//  1) Mod yükleyici önbelleği (.fabric, .quilt, .mixin.out) silinir; oyun açılışta yeniden oluşturur
//     ve modlar onarılır (modonar.rs): uyumsuz, eksik, bozuk ya da iki kez kurulu olanlar
//  2) Seçili sürümün oyun dosyaları doğrulanır, eksik ya da bozuk olanlar yeniden indirilir
//  3) Java çalıştırılıp denenir; çalışmıyorsa (launcher'ın indirdiği Java ise) silinip yeniden indirilir
// Daha ileri adımlar ayrı düğmelerle: modsuz deneme (oyun.rs) ve oyun ayarlarını sıfırlama (aşağıda).
use crate::ortak::*;
use serde_json::{json, Value};
use std::path::Path;
use std::time::Duration;

fn adim(durum: &str, yazi: &str) -> Value {
    json!({ "d": durum, "y": yazi })
}

/// Dönen adımlar: {"d": "yapildi" | "saglam" | "uyari", "y": yazı}. Bir adım olmazsa kalanlar yine yapılır.
pub async fn onar(mc: &str, yukleyici: &str, sunucu: Option<&str>) -> Vec<Value> {
    let mut l: Vec<Value> = vec![];
    let kok = oyun_klasoru();

    // 1) Mod yükleyici önbelleği ve modlar
    let mut silinen = 0;
    for ad in [".fabric", ".quilt", ".mixin.out"] {
        let k = kok.join(ad);
        if k.exists() && std::fs::remove_dir_all(&k).is_ok() {
            silinen += 1;
        }
    }
    if silinen > 0 {
        l.push(adim("yapildi", "Mod yükleyici önbelleği temizlendi"));
    }
    if ["fabric", "quilt", "forge", "neoforge"].contains(&yukleyici) {
        l.extend(crate::modonar::onar(mc, yukleyici, sunucu, &[]).await);
    }

    // 2) Oyun dosyaları: yükleme yeniden çalışır, sağlam dosyalar atlanır, eksik/bozuk olanlar iner
    log(format!("Onar: {mc} dosyaları doğrulanıyor"));
    match crate::surumler::yukle(mc).await {
        Ok(json) => {
            l.push(adim("saglam", "Oyun dosyaları doğrulandı"));
            // 3) Java
            l.push(match java_onar(crate::surumler::java_surumu(&json), mc).await {
                Ok(true) => adim("yapildi", "Java yeniden indirildi"),
                Ok(false) => adim("saglam", "Java sağlam"),
                Err(h) => adim("uyari", &h),
            });
        }
        Err(h) => l.push(adim("uyari", &format!("Oyun dosyaları doğrulanamadı: {h}"))),
    }
    let ozet: Vec<String> = l.iter().map(|a| metin(a, "y")).collect();
    log(format!("Onar bitti: {}", ozet.join(", ")));
    l
}

/// true: bozuktu, yeniden indirildi
async fn java_onar(surum: u64, mc: &str) -> Sonuc<bool> {
    let java = crate::java::hazirla(surum, mc).await?;
    if java_calisiyor(&java).await {
        return Ok(false);
    }
    let bizim = ana_klasor().join("java").join(surum.to_string());
    if !java.starts_with(&bizim) {
        return Err(format!("Java çalışmıyor: {}", java.display()));
    }
    log(format!("Onar: Java {surum} çalışmıyor, yeniden indiriliyor"));
    let _ = std::fs::remove_dir_all(&bizim);
    let yeni = crate::java::hazirla(surum, mc).await?;
    if java_calisiyor(&yeni).await {
        Ok(true)
    } else {
        Err("Java yeniden indirildi ama yine çalışmıyor. Antivirüs engelliyor olabilir.".into())
    }
}

/// `java -version` 20 saniye içinde başarıyla bitiyor mu?
async fn java_calisiyor(java: &Path) -> bool {
    let mut k = tokio::process::Command::new(java);
    k.arg("-version").stdout(std::process::Stdio::null()).stderr(std::process::Stdio::null());
    #[cfg(windows)]
    k.creation_flags(PENCERESIZ);
    match tokio::time::timeout(Duration::from_secs(20), k.status()).await {
        Ok(Ok(d)) => d.success(),
        _ => false,
    }
}

/// Oyun ayarlarını (options.txt) sıfırlar: eskisi tarihli adla yedeklenir, oyun açılışta yenisini oluşturur.
pub fn ayarlari_sifirla() -> Sonuc<String> {
    let yol = oyun_klasoru().join("options.txt");
    if !yol.exists() {
        return Ok("Oyun ayarları zaten varsayılan.".into());
    }
    let yedek = format!("options.txt.yedek-{}", chrono::Local::now().format("%Y%m%d-%H%M%S"));
    std::fs::rename(&yol, oyun_klasoru().join(&yedek)).map_err(|e| format!("Ayarlar sıfırlanamadı: {e}"))?;
    log(format!("Oyun ayarları sıfırlandı, eskisi: {yedek}"));
    Ok(yedek)
}
