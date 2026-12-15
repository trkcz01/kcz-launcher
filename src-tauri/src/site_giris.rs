//! Sitedeki "Launcher ile giriş" düğmesi: kcz:// adresi launcher'ı açar (açıksa öne getirir), launcher
//! "Siteye giriş yapılsın mı?" diye sorar; evet denirse tek kullanımlık kodla site, oyuncunun kendi tarayıcısında açılır.
//! Adres hiçbir bilgi taşımaz: başka bir site bu adresi açtırsa bile giriş, oyuncunun kendi tarayıcısında kendi hesabına olur.

use std::sync::atomic::{AtomicBool, Ordering::SeqCst};
use tauri::Emitter;

static BEKLEYEN: AtomicBool = AtomicBool::new(false);

/// Komut satırında kcz:// adresi var mı
pub fn argumandan(args: &[String]) -> bool {
    args.iter().skip(1).any(|a| a.to_ascii_lowercase().starts_with("kcz://"))
}

/// Launcher bu adresle yeni açıldı: arayüz yüklenince soracak
pub fn beklet() {
    BEKLEYEN.store(true, SeqCst);
}

/// Açık launcher'a geldi: arayüze hemen ilet
pub fn ilet(app: &tauri::AppHandle) {
    let _ = app.emit("site-giris", ());
}

#[tauri::command]
pub fn site_giris_bekleyen() -> bool {
    BEKLEYEN.swap(false, SeqCst)
}

/// kcz:// adresini bu launcher'a bağlar (her açılışta; yönetici izni gerekmez, sadece bu kullanıcı için)
pub fn kaydet() {
    #[cfg(windows)]
    {
        use winreg::enums::HKEY_CURRENT_USER;
        let Ok(exe) = std::env::current_exe() else { return };
        let exe = exe.to_string_lossy().to_string();
        let kok = winreg::RegKey::predef(HKEY_CURRENT_USER);
        let Ok((k, _)) = kok.create_subkey(r"Software\Classes\kcz") else { return };
        let _ = k.set_value("", &"URL:KCZ Launcher");
        let _ = k.set_value("URL Protocol", &"");
        if let Ok((s, _)) = k.create_subkey("DefaultIcon") {
            let _ = s.set_value("", &format!("\"{exe}\",0"));
        }
        if let Ok((s, _)) = k.create_subkey(r"shell\open\command") {
            let _ = s.set_value("", &format!("\"{exe}\" \"%1\""));
        }
    }
    #[cfg(target_os = "linux")]
    {
        // AppImage ise kendi dosyası, değilse kurulu program
        let yol = std::env::var("APPIMAGE")
            .ok()
            .filter(|x| !x.is_empty())
            .or_else(|| std::env::current_exe().ok().map(|p| p.to_string_lossy().to_string()));
        let (Some(yol), Ok(ev)) = (yol, std::env::var("HOME")) else { return };
        if yol.contains('"') || yol.contains('\n') {
            return;
        }
        let klasor = std::path::Path::new(&ev).join(".local/share/applications");
        let _ = std::fs::create_dir_all(&klasor);
        let dosya = klasor.join("kcz-launcher-giris.desktop");
        let icerik = format!(
            "[Desktop Entry]\nType=Application\nName=KCZ Launcher\nExec=\"{yol}\" %u\nNoDisplay=true\nMimeType=x-scheme-handler/kcz;\n"
        );
        if std::fs::read_to_string(&dosya).ok().as_deref() != Some(icerik.as_str()) && std::fs::write(&dosya, icerik).is_ok() {
            let _ = std::process::Command::new("xdg-mime").args(["default", "kcz-launcher-giris.desktop", "x-scheme-handler/kcz"]).status();
        }
    }
}
