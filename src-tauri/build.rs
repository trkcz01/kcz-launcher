// Derleme betiği: KÇZ Client modunun derlenmiş jar dosyalarını launcher'ın içine gömer.
// istemci-mod/cikti/kcz-client-<sürüm>.jar (TAURI-KUR.bat oluşturur). Yoksa launcher yine derlenir.
use std::path::Path;

/// Launcher'ın sürümü tek yerden gelir: tauri.conf.json (kodda env!("KCZ_SURUM"))
fn surumu_ver() {
    println!("cargo:rerun-if-changed=tauri.conf.json");
    let metin = std::fs::read_to_string("tauri.conf.json").expect("tauri.conf.json okunamadı");
    let ayar: serde_json::Value = serde_json::from_str(&metin).expect("tauri.conf.json bozuk");
    let surum = ayar["version"].as_str().expect("tauri.conf.json içinde version yok");
    println!("cargo:rustc-env=KCZ_SURUM={surum}");
}

fn main() {
    surumu_ver();
    let klasor = Path::new("../istemci-mod/cikti");
    println!("cargo:rerun-if-changed=../istemci-mod/cikti");
    let mut kod = String::from("pub static JARLAR: &[(&str, &[u8])] = &[\n");
    if let Ok(d) = std::fs::read_dir(klasor) {
        let mut dosyalar: Vec<_> = d.flatten().collect();
        dosyalar.sort_by_key(|e| e.file_name());
        for e in dosyalar {
            let ad = e.file_name().to_string_lossy().to_string();
            let Some(surum) = ad.strip_prefix("kcz-client-").and_then(|x| x.strip_suffix(".jar")) else {
                continue;
            };
            let Ok(tam) = std::fs::canonicalize(e.path()) else { continue };
            let mut yol = tam.display().to_string();
            if let Some(x) = yol.strip_prefix(r"\\?\") {
                yol = x.to_string();
            }
            println!("cargo:rerun-if-changed={yol}");
            kod.push_str(&format!("    ({surum:?}, include_bytes!({yol:?})),\n"));
        }
    }
    kod.push_str("];\n");
    let cikti = Path::new(&std::env::var("OUT_DIR").unwrap()).join("istemci_jarlar.rs");
    std::fs::write(cikti, kod).unwrap();
    tauri_build::build()
}
