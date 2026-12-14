// Windows'ta konsol penceresi açılmasın
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

fn main() {
    // Linux'ta kullanılabilir ekran kartı yoksa WebKit'in varsayılan çizim yolu pencereyi saniyede 1-2 kareye düşürüyor
    #[cfg(target_os = "linux")]
    if std::env::var_os("WEBKIT_DISABLE_DMABUF_RENDERER").is_none() {
        let kart_var = (128..136).any(|n| std::fs::OpenOptions::new().read(true).write(true).open(format!("/dev/dri/renderD{n}")).is_ok());
        if !kart_var {
            std::env::set_var("WEBKIT_DISABLE_DMABUF_RENDERER", "1");
        }
    }
    kcz_launcher_lib::run()
}
