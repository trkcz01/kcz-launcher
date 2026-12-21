//! "Onar"ın mod bölümü: birbirini tutmayan, eksik, bozuk ya da iki kez kurulu modları gerçekten düzeltir ve
//! ne yaptığını adım adım döndürür. Örnek: Sodium 0.9.4, Iris 1.11.4 ile çalışmaz ve Nvidium 0.9.1/0.9.2 ister;
//! üçüyle de uyumlu olan Sodium 0.9.2 bulunup kurulur. Uyumlu sürüm yoksa sorunu çıkaran mod kapatılır (silinmez).
use crate::modlar;
use crate::ortak::*;
use crate::uyum::{self, Kaynak, ModBilgi};
use serde_json::{json, Value};
use std::path::{Path, PathBuf};

/// Bir mod için denenecek en çok sürüm
const EN_COK_SURUM: usize = 10;

#[derive(Clone)]
struct Kutu {
    yol: PathBuf,
    kaynak: Kaynak,
    bilgi: ModBilgi,
    /// Jar'ın içindeki modlar: (kimlik, sürüm)
    ic: Vec<(String, String)>,
}

#[derive(Debug, Clone, PartialEq)]
enum Sorun {
    /// kim, neyle (sıra)
    Uyumsuz(usize, usize),
    /// kim, eksik modun kimliği
    Eksik(usize, String),
}

impl Sorun {
    fn ilgili(&self, i: usize) -> bool {
        match self {
            Sorun::Uyumsuz(a, b) => *a == i || *b == i,
            Sorun::Eksik(a, _) => *a == i,
        }
    }
}

fn adim(durum: &str, yazi: String) -> Value {
    log(format!("Onar: {yazi}"));
    json!({ "d": durum, "y": yazi })
}

/// Yükleyicinin kendisinin sağladıkları: bunların eksikliğine bakılmaz
fn yukleyicinin(id: &str) -> bool {
    ["java", "fabricloader", "fabric-loader", "quilt_loader", "quilt_base", "mixinextras"].contains(&id)
}

/// Mod takımındaki bütün sorunlar. Kuralını anlayamadığımız bir şey sorun sayılmaz.
fn sorunlar(k: &[Kutu], mc: &str) -> Vec<Sorun> {
    let mut l: Vec<Sorun> = vec![];
    for (i, m) in k.iter().enumerate() {
        for (hedef, kurallar) in &m.bilgi.bozar {
            for (j, h) in k.iter().enumerate() {
                if i != j
                    && (h.bilgi.id == *hedef || h.bilgi.saglar.contains(hedef))
                    && kurallar.iter().any(|r| uyum::kural_tutar(r, &h.bilgi.surum))
                {
                    l.push(Sorun::Uyumsuz(i, j));
                }
            }
        }
        for (hedef, kurallar) in &m.bilgi.gerek {
            if yukleyicinin(hedef) {
                continue;
            }
            if hedef == "minecraft" {
                if uyum::kural_durumu(kurallar, mc) == Some(false) {
                    l.push(Sorun::Uyumsuz(i, i));
                }
                continue;
            }
            // Bu kimliği veren her şey: modun kendisi ya da bir jar'ın içindeki
            let mut veren: Vec<(usize, &str, bool)> = vec![];
            for (j, h) in k.iter().enumerate() {
                if h.bilgi.id == *hedef || h.bilgi.saglar.contains(hedef) {
                    veren.push((j, &h.bilgi.surum, true));
                }
                veren.extend(h.ic.iter().filter(|(id, _)| id == hedef).map(|(_, s)| (j, s.as_str(), false)));
            }
            if veren.is_empty() {
                l.push(Sorun::Eksik(i, hedef.clone()));
            } else if veren.iter().all(|(_, s, _)| uyum::kural_durumu(kurallar, s) == Some(false)) {
                let j = veren.iter().find(|(_, _, ust)| *ust).unwrap_or(&veren[0]).0;
                l.push(Sorun::Uyumsuz(i, j));
            }
        }
    }
    l.dedup();
    l
}

/// Küçük olan iyi. Eksik mod kurulabildiği için uyumsuzluktan hafif sayılır.
fn puan(s: &[Sorun]) -> usize {
    s.iter().map(|x| if matches!(x, Sorun::Uyumsuz(..)) { 2 } else { 1 }).sum()
}

fn degistir(k: &[Kutu], i: usize, yeni: Kutu) -> Vec<Kutu> {
    let mut l = k.to_vec();
    l[i] = yeni;
    l
}

/// Sorunu en çok azaltan kapatma. Eşitlikte launcher'ın eklediği, sonra uyumsuzluğu bildiren mod gider.
fn kapatilacak(k: &[Kutu], mc: &str) -> Option<usize> {
    let s = sorunlar(k, mc);
    let mut en_iyi: Option<((usize, u8, bool), usize)> = None;
    for (i, m) in k.iter().enumerate() {
        if m.kaynak == Kaynak::Cekirdek || !s.iter().any(|x| x.ilgili(i)) {
            continue;
        }
        let mut kalan = k.to_vec();
        kalan.remove(i);
        let p = puan(&sorunlar(&kalan, mc));
        if p >= puan(&s) {
            continue;
        }
        let sira = match m.kaynak {
            Kaynak::Performans => 0,
            Kaynak::Eklenti => 1,
            _ => 2,
        };
        let bildiren = s.iter().any(|x| matches!(x, Sorun::Uyumsuz(a, _) | Sorun::Eksik(a, _) if *a == i));
        let anahtar = (p, sira, !bildiren);
        if en_iyi.as_ref().map_or(true, |(e, _)| anahtar < *e) {
            en_iyi = Some((anahtar, i));
        }
    }
    en_iyi.map(|(_, i)| i)
}

/// Profilin modları ve son açılışta launcher'ın ekledikleri. İkinci liste: bozuk (açılamayan) dosyalar.
fn topla(mc: &str, yukleyici: &str, sunucu: Option<&str>) -> (Vec<Kutu>, Vec<(PathBuf, Kaynak)>) {
    let mut dosyalar: Vec<(PathBuf, Kaynak)> = std::fs::read_dir(modlar::profil_klasoru(yukleyici, mc, sunucu))
        .map(|d| d.flatten().map(|e| (e.path(), Kaynak::Kullanici)).collect())
        .unwrap_or_default();
    if let Some((m, y, s, ek)) = modlar::son_esitleme() {
        if m == mc && y == yukleyici && s.as_deref() == sunucu {
            for yol in ek {
                let klasor = yol.parent().map(|p| p.display().to_string().to_lowercase()).unwrap_or_default();
                let tur = if klasor.contains("kcz-performans") {
                    Kaynak::Performans
                } else if klasor.contains("kcz-istemci") {
                    Kaynak::Cekirdek
                } else {
                    Kaynak::Eklenti
                };
                dosyalar.push((yol, tur));
            }
        }
    }
    dosyalar.sort_by(|a, b| (a.1 != Kaynak::Kullanici, &a.0).cmp(&(b.1 != Kaynak::Kullanici, &b.0)));
    let kapali = modlar::kapali_modlar();
    let mut k: Vec<Kutu> = vec![];
    let mut bozuk = vec![];
    for (yol, kaynak) in dosyalar {
        if !yol.is_file() || !yol.to_string_lossy().to_lowercase().ends_with(".jar") {
            continue;
        }
        let saglam = std::fs::File::open(&yol).ok().is_some_and(|f| zip::ZipArchive::new(f).is_ok());
        if !saglam {
            bozuk.push((yol, kaynak));
            continue;
        }
        let Some((bilgi, ic)) = uyum::oku_tam(&yol) else { continue };
        // Launcher'ın eklediği, oyuncuda zaten varsa ya da kapatıldıysa oyuna konmaz
        if kaynak != Kaynak::Kullanici && (kapali.contains_key(&bilgi.id) || k.iter().any(|x| x.bilgi.id == bilgi.id)) {
            continue;
        }
        k.push(Kutu { yol, kaynak, bilgi, ic });
    }
    (k, bozuk)
}

async fn oku(mc: &str, yukleyici: &str, sunucu: Option<&str>) -> Sonuc<(Vec<Kutu>, Vec<(PathBuf, Kaynak)>)> {
    let (m, y, s) = (mc.to_string(), yukleyici.to_string(), sunucu.map(String::from));
    tokio::task::spawn_blocking(move || topla(&m, &y, s.as_deref())).await.h()
}

/// "Güncelle"den önce ve sonra bakılır: (puan, ilk uyumsuzluğun yazısı)
pub async fn durum(mc: &str, yukleyici: &str, sunucu: Option<&str>) -> Sonuc<(usize, Vec<(String, String)>)> {
    let (k, _) = oku(mc, yukleyici, sunucu).await?;
    let s = sorunlar(&k, mc);
    let ciftler = s
        .iter()
        .filter_map(|x| match x {
            Sorun::Uyumsuz(a, b) if a != b => Some((k[*a].bilgi.ad.clone(), k[*b].bilgi.ad.clone())),
            _ => None,
        })
        .collect();
    Ok((puan(&s), ciftler))
}

/// Sürümü geçici klasöre indirir
async fn aday_indir(surum: &Value, gecici: &Path) -> Sonuc<PathBuf> {
    let d = modlar::ana_dosya(surum).ok_or("Sürümün dosyası yok.")?;
    let url = metin(&d, "url");
    if !url.starts_with("https://cdn.modrinth.com/") {
        return Err("Beklenmeyen indirme adresi.".into());
    }
    let sha = metin(&d["hashes"], "sha1");
    if sha.is_empty() || !sha.bytes().all(|b| b.is_ascii_hexdigit()) {
        return Err("Sürümün özeti yok.".into());
    }
    let yol = gecici.join(format!("{sha}.jar"));
    if !yol.exists() {
        indir(&url, &yol, Some(&sha), d["size"].as_u64(), |_, _| {}).await?;
    }
    Ok(yol)
}

struct Aday {
    sira: usize,
    proje: String,
    surum: Value,
    kutu: Kutu,
}

/// Sorunlu modlardan birinin, takımın kalanıyla uyumlu başka bir sürümü. En yeniden eskiye bakılır.
async fn uyumlu_surum(k: &[Kutu], mc: &str, yukleyici: &str, gecici: &Path) -> Sonuc<Option<Aday>> {
    let s = sorunlar(k, mc);
    let simdi = puan(&s);
    // Önce istenen (karşıdaki) mod, sonra isteyen
    let mut ilgili: Vec<usize> = vec![];
    for x in &s {
        if let Sorun::Uyumsuz(_, b) = x {
            if !ilgili.contains(b) {
                ilgili.push(*b);
            }
        }
    }
    for x in &s {
        let (Sorun::Uyumsuz(a, _) | Sorun::Eksik(a, _)) = x;
        if !ilgili.contains(a) {
            ilgili.push(*a);
        }
    }
    let mut surumler: Vec<(usize, String, Vec<Value>)> = vec![];
    for i in ilgili {
        if k[i].kaynak == Kaynak::Cekirdek {
            continue;
        }
        if let Some(p) = modlar::proje_bul(&k[i].yol).await {
            let mut l = modlar::surumleri(&p, mc, yukleyici).await?;
            l.truncate(EN_COK_SURUM);
            surumler.push((i, p, l));
        }
    }
    let mut en_iyi: Option<(usize, Aday)> = None;
    for n in 0..EN_COK_SURUM {
        for (i, proje, l) in &surumler {
            let Some(surum) = l.get(n) else { continue };
            let ad = modlar::ana_dosya(surum).map(|d| metin(&d, "filename")).unwrap_or_default();
            if k[*i].yol.file_name().is_some_and(|x| x.to_string_lossy() == ad) {
                continue;
            }
            let yol = aday_indir(surum, gecici).await?;
            let Some((bilgi, ic)) = uyum::oku_tam(&yol) else { continue };
            // Başka bir modun dosyası çıkarsa kullanılmaz
            if bilgi.id != k[*i].bilgi.id {
                continue;
            }
            let kutu = Kutu { yol, kaynak: k[*i].kaynak, bilgi, ic };
            let sonra = sorunlar(&degistir(k, *i, kutu.clone()), mc);
            let p = puan(&sonra);
            if p >= simdi || en_iyi.as_ref().is_some_and(|(e, _)| p >= *e) {
                continue;
            }
            let temiz = !sonra.iter().any(|x| x.ilgili(*i));
            let aday = Aday { sira: *i, proje: proje.clone(), surum: surum.clone(), kutu };
            if temiz {
                return Ok(Some(aday));
            }
            en_iyi = Some((p, aday));
        }
    }
    Ok(en_iyi.map(|(_, a)| a))
}

/// Bu modla sorunu olan modların adları ("Iris, Nvidium")
fn karsidakiler(k: &[Kutu], s: &[Sorun], i: usize) -> String {
    let mut l: Vec<String> = vec![];
    for x in s {
        let ad = match x {
            Sorun::Uyumsuz(a, b) if a == b && *a == i => "Minecraft".to_string(),
            Sorun::Uyumsuz(a, b) if *a == i => k[*b].bilgi.ad.clone(),
            Sorun::Uyumsuz(a, b) if *b == i => k[*a].bilgi.ad.clone(),
            Sorun::Eksik(a, id) if *a == i => id.clone(),
            _ => continue,
        };
        if !l.contains(&ad) {
            l.push(ad);
        }
    }
    l.join(", ")
}

/// Profilin modlarını onarır. `eksik`: Fabric'in hata yazısında eksik ya da eski dediği modlar.
/// Dönen adımlar: {"d": "yapildi" | "saglam" | "uyari", "y": yazı}
pub async fn onar(mc: &str, yukleyici: &str, sunucu: Option<&str>, eksik: &[String]) -> Vec<Value> {
    let gecici = ana_klasor().join("onar-gecici");
    let _ = std::fs::remove_dir_all(&gecici);
    let mut adimlar: Vec<Value> = vec![];
    if let Err(h) = calistir(mc, yukleyici, sunucu, eksik, &gecici, &mut adimlar).await {
        adimlar.push(adim("uyari", format!("Modların onarımı yarım kaldı: {h}")));
    }
    let _ = std::fs::remove_dir_all(&gecici);
    adimlar
}

async fn calistir(mc: &str, yukleyici: &str, sunucu: Option<&str>, eksik: &[String], gecici: &Path, adimlar: &mut Vec<Value>) -> Sonuc<()> {
    let klasor = modlar::profil_klasoru(yukleyici, mc, sunucu);
    // İnternet yoksa hiçbir moda dokunulmaz (yoksa "uyumlu sürümü yok" sanılıp mod kapatılırdı)
    modlar::surumleri("P7dR8mSH", mc, yukleyici).await?;

    let mut kurulan = modlar::onar(mc, yukleyici, sunucu).await?;
    if !eksik.is_empty() {
        kurulan.extend(modlar::eksikleri_kur(mc, yukleyici, sunucu, eksik).await?);
    }

    // 1) Bozuk dosyalar
    let (k, bozuk) = oku(mc, yukleyici, sunucu).await?;
    for (yol, kaynak) in bozuk {
        let ad = yol.file_name().map(|a| a.to_string_lossy().to_string()).unwrap_or_default();
        if kaynak != Kaynak::Kullanici {
            // Launcher'ın klasörü: hazır işareti silinince oyun açılırken yeniden iner
            let _ = std::fs::remove_file(&yol);
            let _ = std::fs::remove_file(yol.with_file_name(".kcz-hazir.json"));
            adimlar.push(adim("yapildi", format!("{ad} dosyası bozuktu, oyun açılırken yeniden inecek")));
            continue;
        }
        let (proje, eski_surum) = modlar::kayitli(&yol);
        let mut yenilendi = false;
        if !proje.is_empty() {
            let l = modlar::surumleri(&proje, mc, yukleyici).await?;
            if let Some(v) = l.iter().find(|v| metin(v, "version_number") == eski_surum).or(l.first()) {
                let jar = aday_indir(v, gecici).await?;
                modlar::surum_yerlestir(&klasor, &proje, &ad, v, &jar, Some(&ad), "").await?;
                yenilendi = true;
            }
        }
        if yenilendi {
            adimlar.push(adim("yapildi", format!("{ad} dosyası bozuktu, yeniden indirildi")));
        } else {
            modlar::ac_kapat("mod", mc, yukleyici, sunucu, &ad, false)?;
            adimlar.push(adim("yapildi", format!("{ad} dosyası bozuk olduğu için kapatıldı")));
        }
    }

    // 2) Aynı mod iki kez kuruluysa yenisi kalır
    let mut kalan: Vec<&Kutu> = vec![];
    for m in k.iter().filter(|m| m.kaynak == Kaynak::Kullanici) {
        let Some(i) = kalan.iter().position(|x| x.bilgi.id == m.bilgi.id) else {
            kalan.push(m);
            continue;
        };
        let eski = if uyum::daha_yeni(&m.bilgi.surum, &kalan[i].bilgi.surum) { std::mem::replace(&mut kalan[i], m) } else { m };
        let ad = eski.yol.file_name().map(|a| a.to_string_lossy().to_string()).unwrap_or_default();
        modlar::ac_kapat("mod", mc, yukleyici, sunucu, &ad, false)?;
        adimlar.push(adim("yapildi", format!("{} iki kez kuruluydu, eskisi kapatıldı", eski.bilgi.ad)));
    }

    // 3) Eksik ve uyumsuz modlar: her turda bir düzeltme, sorun kalmayana kadar
    let mut denenen: Vec<String> = vec![];
    for _ in 0..25 {
        let (k, _) = oku(mc, yukleyici, sunucu).await?;
        let s = sorunlar(&k, mc);
        if s.is_empty() {
            break;
        }
        let mut yeni: Vec<String> = vec![];
        for x in &s {
            if let Sorun::Eksik(_, id) = x {
                if !denenen.contains(id) && !yeni.contains(id) {
                    yeni.push(id.clone());
                }
            }
        }
        if !yeni.is_empty() {
            denenen.extend(yeni.iter().cloned());
            kurulan.extend(modlar::eksikleri_kur(mc, yukleyici, sunucu, &yeni).await?);
            continue;
        }
        if let Some(a) = uyumlu_surum(&k, mc, yukleyici, gecici).await? {
            let eski = &k[a.sira];
            let eski_ad = eski.yol.file_name().map(|x| x.to_string_lossy().to_string()).unwrap_or_default();
            let kendi = eski.kaynak == Kaynak::Kullanici;
            // Daha eskisine dönüldüyse "Güncelle" bu sürümü yeniden önermesin
            let birakilan = if uyum::daha_yeni(&eski.bilgi.surum, &a.kutu.bilgi.surum) { modlar::kayitli(&eski.yol).1 } else { String::new() };
            modlar::surum_yerlestir(&klasor, &a.proje, &eski.bilgi.ad, &a.surum, &a.kutu.yol, kendi.then_some(eski_ad.as_str()), &birakilan).await?;
            adimlar.push(adim(
                "yapildi",
                format!("{}: {} yerine {} kuruldu ({} ile uyumlu)", eski.bilgi.ad, eski.bilgi.surum, a.kutu.bilgi.surum, karsidakiler(&k, &s, a.sira)),
            ));
            continue;
        }
        let Some(i) = kapatilacak(&k, mc) else { break };
        let m = &k[i];
        let kimle = karsidakiler(&k, &s, i);
        if m.kaynak == Kaynak::Kullanici {
            let ad = m.yol.file_name().map(|x| x.to_string_lossy().to_string()).unwrap_or_default();
            modlar::ac_kapat("mod", mc, yukleyici, sunucu, &ad, false)?;
            adimlar.push(adim("yapildi", format!("{} kapatıldı: {kimle} ile çalışan sürümü yok. Modlar > Yüklü'den açabilirsin", m.bilgi.ad)));
        } else {
            let mut l = modlar::kapali_modlar();
            l.insert(m.bilgi.id.clone(), json!({ "ad": m.bilgi.ad, "zaman": chrono::Local::now().to_rfc3339() }));
            modlar::kapali_yaz(&l);
            adimlar.push(adim("yapildi", format!("{} kapatıldı: {kimle} ile çalışan sürümü yok. Ayarlar > Oyun'dan açabilirsin", m.bilgi.ad)));
        }
    }

    kurulan.sort();
    kurulan.dedup();
    for ad in kurulan.iter().rev() {
        adimlar.insert(0, adim("yapildi", format!("{ad} kuruldu ya da güncellendi")));
    }

    // Son durum: gerçekten düzeldi mi?
    let (k, _) = oku(mc, yukleyici, sunucu).await?;
    let s = sorunlar(&k, mc);
    for x in &s {
        adimlar.push(match x {
            Sorun::Uyumsuz(a, b) if a == b => adim("uyari", format!("{} bu Minecraft sürümüyle uyumsuz, düzeltilemedi", k[*a].bilgi.ad)),
            Sorun::Uyumsuz(a, b) => adim("uyari", format!("{} ile {} hâlâ uyumsuz", k[*a].bilgi.ad, k[*b].bilgi.ad)),
            Sorun::Eksik(a, id) => adim("uyari", format!("{} için gereken {id} bulunamadı", k[*a].bilgi.ad)),
        });
    }
    if s.is_empty() && !k.is_empty() {
        adimlar.push(adim("saglam", format!("{} mod kontrol edildi, hepsi birbiriyle uyumlu", k.len())));
    }
    Ok(())
}

#[cfg(test)]
mod testler {
    use super::*;

    fn kutu(json: &str, kaynak: Kaynak) -> Kutu {
        Kutu { yol: PathBuf::new(), kaynak, bilgi: uyum::cozumle(json).unwrap(), ic: vec![] }
    }

    fn takim(sodium: &str) -> Vec<Kutu> {
        let bozar = if sodium.starts_with("0.9.4") { "<=1.11.4" } else { "<=1.11.2" };
        vec![
            kutu(&format!(r#"{{"id":"sodium","version":"{sodium}","breaks":{{"iris":"{bozar}"}}}}"#), Kaynak::Kullanici),
            kutu(r#"{"id":"iris","version":"1.11.4+mc26.2","depends":{"sodium":"0.9.x","minecraft":"26.2"}}"#, Kaynak::Kullanici),
            kutu(r#"{"id":"nvidium","version":"0.4.4-beta6","depends":{"sodium":["0.9.1","0.9.2"]}}"#, Kaynak::Eklenti),
        ]
    }

    #[test]
    fn sodium_iris_nvidium() {
        let s = sorunlar(&takim("0.9.4+mc26.2"), "26.2");
        assert_eq!(s, vec![Sorun::Uyumsuz(0, 1), Sorun::Uyumsuz(2, 0)]);
        assert!(sorunlar(&takim("0.9.2+mc26.2"), "26.2").is_empty());
    }

    /// Gerçek hata, gerçek dosyalarla: Sodium 0.9.4 + Iris 1.11.4 + Nvidium (26.2). İnternet ister:
    /// `cargo test -- --ignored` (boş bir XDG_DATA_HOME ile)
    #[tokio::test]
    #[ignore]
    async fn gercek_onarim() {
        let (mc, y) = ("26.2", "fabric");
        let klasor = modlar::profil_klasoru(y, mc, None);
        for (slug, bas) in [("sodium", "0.9.4"), ("iris", "1.11.4"), ("nvidium", "0.4.4")] {
            let l = modlar::surumleri(slug, mc, y).await.unwrap();
            let v = l.iter().find(|v| metin(v, "version_number").contains(bas)).expect(slug);
            let jar = aday_indir(v, &ana_klasor().join("sinama")).await.unwrap();
            let proje = metin(v, "project_id");
            modlar::surum_yerlestir(&klasor, &proje, slug, v, &jar, None, "").await.unwrap();
        }
        assert!(durum(mc, y, None).await.unwrap().0 > 0, "hata oluşmalıydı");
        let adimlar = onar(mc, y, None, &[]).await;
        for a in &adimlar {
            println!("{} | {}", metin(a, "d"), metin(a, "y"));
        }
        assert_eq!(durum(mc, y, None).await.unwrap().0, 0);
        assert!(adimlar.iter().all(|a| metin(a, "d") != "uyari"));
        let (k, _) = oku(mc, y, None).await.unwrap();
        for id in ["sodium", "iris", "nvidium"] {
            assert!(k.iter().any(|x| x.bilgi.id == id), "{id} kaybolmamalı");
        }
        // Bozan sürüm bir daha önerilmez, elle istenirse geri alınır
        let g = modlar::guncellemeler("mod", mc, y, None).await.unwrap();
        println!("güncellemeler: {g:?}");
        assert!(!g.iter().any(|x| metin(x, "ad").to_lowercase().contains("sodium")));
        let sodium = k.iter().find(|x| x.bilgi.id == "sodium").unwrap();
        let e = modlar::guncelle(&modlar::kayitli(&sodium.yol).0, "mod", mc, y, None).await;
        println!("güncelle: {e:?}");
        assert!(e.is_err());
        assert_eq!(durum(mc, y, None).await.unwrap().0, 0);

        // Bozuk dosya yeniden iner
        std::fs::write(&sodium.yol, b"bozuk").unwrap();
        let adimlar = onar(mc, y, None, &[]).await;
        println!("{adimlar:?}");
        assert!(adimlar.iter().any(|a| metin(a, "y").contains("yeniden indirildi")));
        assert_eq!(durum(mc, y, None).await.unwrap().0, 0);
    }

    #[test]
    fn eksik_mod_ve_kapatma() {
        let mut k = takim("0.9.2+mc26.2");
        k.remove(0);
        assert_eq!(sorunlar(&k, "26.2").len(), 2);
        // Kütüphane değil, onu isteyen mod kapanır
        let k = vec![
            kutu(r#"{"id":"lib","version":"1.0"}"#, Kaynak::Kullanici),
            kutu(r#"{"id":"a","version":"1.0","depends":{"lib":">=2.0"}}"#, Kaynak::Kullanici),
            kutu(r#"{"id":"b","version":"1.0","depends":{"lib":"*"}}"#, Kaynak::Kullanici),
        ];
        assert_eq!(kapatilacak(&k, "26.2"), Some(1));
    }
}
