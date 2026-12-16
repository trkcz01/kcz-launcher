// Pencere, görev çubuğu ve tepsi simgesi temaya ve vurgu rengine göre (12-16).
// Arayüz o an görünen logoyu 256×256 PNG olarak çizip gönderir. Windows'ta görev çubuğu hemen değişir
// (sabitlenen kısayol exe'nin kendi simgesiyle kalır). Linux'ta görev çubuğu ve uygulama menüsü simgeyi
// ~/.local/share/icons'tan aldığı için oraya da yazılır; AppImage'da menüde görünen bir kayıt da açılır.
use base64::Engine;
use tauri::Manager;

const EN_FAZLA: usize = 512 * 1024;

#[tauri::command]
pub fn pencere_simgesi(app: tauri::AppHandle, png: String) -> bool {
    let Ok(baytlar) = base64::engine::general_purpose::STANDARD.decode(png.trim()) else { return false };
    if baytlar.len() > EN_FAZLA || !baytlar.starts_with(b"\x89PNG") {
        return false;
    }
    let Ok(resim) = tauri::image::Image::from_bytes(&baytlar) else { return false };
    if let Some(w) = app.get_webview_window("main") {
        let _ = w.set_icon(resim.clone());
    }
    if let Some(t) = app.tray_by_id("kcz") {
        let _ = t.set_icon(Some(resim));
    }
    #[cfg(target_os = "linux")]
    linux_menu(&baytlar);
    true
}

#[cfg(target_os = "linux")]
fn linux_menu(png: &[u8]) {
    let paylas = match std::env::var("XDG_DATA_HOME").ok().filter(|x| !x.is_empty()) {
        Some(x) => std::path::PathBuf::from(x),
        None => match std::env::var("HOME") {
            Ok(h) => std::path::PathBuf::from(h).join(".local/share"),
            Err(_) => return,
        },
    };
    let dosya = paylas.join("icons/hicolor/256x256/apps/kcz-launcher.png");
    let degisti = std::fs::read(&dosya).ok().as_deref() != Some(png);
    if degisti {
        if let Some(k) = dosya.parent() {
            let _ = std::fs::create_dir_all(k);
        }
        let gecici = dosya.with_extension("png.tmp");
        if std::fs::write(&gecici, png).is_ok() {
            let _ = std::fs::rename(&gecici, &dosya);
        }
    }
    // AppImage kendini menüye eklemez: ekle (kurulu paketin kendi kaydı varsa ikincisini açma)
    let appimage = std::env::var("APPIMAGE").ok().filter(|x| !x.is_empty() && !x.contains('"') && !x.contains('\n'));
    let mut yeni_kayit = false;
    if let Some(yol) = appimage {
        let sistemde = ["/usr/share/applications/KCZ Launcher.desktop", "/usr/share/applications/kcz-launcher.desktop"]
            .iter()
            .any(|p| std::path::Path::new(p).exists());
        let kayit = paylas.join("applications/kcz-launcher.desktop");
        if !sistemde {
            let icerik = format!(
                "[Desktop Entry]\nType=Application\nName=KCZ Launcher\nComment=KCZ Launcher\nExec=\"{yol}\" %u\nIcon=kcz-launcher\nStartupWMClass=kcz-launcher\nTerminal=false\nCategories=Game;\n"
            );
            if std::fs::read_to_string(&kayit).ok().as_deref() != Some(icerik.as_str()) {
                let _ = std::fs::create_dir_all(paylas.join("applications"));
                yeni_kayit = std::fs::write(&kayit, icerik).is_ok();
            }
        }
    }
    if yeni_kayit {
        // Menü kaydını hemen tanıt (araç yoksa sessizce geç)
        let k = paylas.join("applications");
        std::thread::spawn(move || {
            let _ = std::process::Command::new("update-desktop-database")
                .arg(k)
                .stdout(std::process::Stdio::null())
                .stderr(std::process::Stdio::null())
                .status();
        });
    }
}
