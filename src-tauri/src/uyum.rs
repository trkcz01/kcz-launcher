//! Oyun açılmadan önce modların birbiriyle uyumu: Fabric modlarının `fabric.mod.json` içindeki
//! "breaks" (şu sürümle çalışmaz) kuralları okunur. Launcher'ın kendi kurduğu bir mod (KCZ Optimizasyon
//! ya da bir eklenti) başka bir modla çakışıyorsa o açılışta oyuna konmaz; yoksa Fabric "Incompatible
//! mods found" deyip oyunu hiç açmaz. Örnek: Shader açıkken Iris'in istediği Sodium 0.9.2 kurulur, More
//! Culling 1.9.2 ise "sodium <=0.9.3-beta.1 ile çalışmam" der.

use serde_json::Value;
use std::cmp::Ordering;
use std::io::Read;
use std::path::{Path, PathBuf};

/// Modun nereden geldiği. Sadece launcher'ın kendi eklediği (Eklenti, Performans) modlar çıkarılabilir.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Kaynak {
    /// Oyuncunun kendi kurduğu modlar
    Kullanici,
    /// KCZ Client ve Fabric API
    Cekirdek,
    /// Ayarlardan açılan eklentiler (Iris, Bobby, sesli sohbet...)
    Eklenti,
    /// KCZ Optimizasyon modları: en kolay vazgeçilen
    Performans,
}

#[derive(Debug, Clone)]
pub struct ModBilgi {
    pub id: String,
    pub ad: String,
    pub surum: String,
    /// Bu jar'ın sağladığı başka kimlikler ("provides")
    pub saglar: Vec<String>,
    /// (hedef mod kimliği, kurallar: herhangi biri tutarsa uyumsuz)
    pub bozar: Vec<(String, Vec<String>)>,
    /// Çalışmak için gereken modların kimlikleri ("depends")
    pub istiyor: Vec<String>,
    /// "depends": (mod kimliği, kurallar: en az biri tutmalı)
    pub gerek: Vec<(String, Vec<String>)>,
}

/// Jar'daki fabric.mod.json. Fabric modu değilse ya da okunamazsa None.
pub fn oku(jar: &Path) -> Option<ModBilgi> {
    let f = std::fs::File::open(jar).ok()?;
    let mut z = zip::ZipArchive::new(f).ok()?;
    let mut g = z.by_name("fabric.mod.json").ok()?;
    let mut s = String::new();
    g.read_to_string(&mut s).ok()?;
    cozumle(&s)
}

pub fn cozumle(metin: &str) -> Option<ModBilgi> {
    let metin = metin.trim_start_matches('\u{feff}');
    // Bazı modların açıklamasında kaçışsız satır sonu/sekme var: Fabric kabul ediyor, serde_json etmiyor
    let v: Value = serde_json::from_str(metin)
        .or_else(|_| serde_json::from_str(&metin.replace(['\r', '\n', '\t'], " ")))
        .ok()?;
    let id = v["id"].as_str()?.to_string();
    let surum = v["version"].as_str().unwrap_or("").to_string();
    let ad = v["name"].as_str().filter(|a| !a.trim().is_empty()).unwrap_or(&id).to_string();
    let saglar = v["provides"]
        .as_array()
        .map(|a| a.iter().filter_map(|x| x.as_str().map(String::from)).collect())
        .unwrap_or_default();
    let istiyor = v["depends"].as_object().map(|m| m.keys().cloned().collect()).unwrap_or_default();
    let (bozar, gerek) = (kurallari_oku(&v["breaks"]), kurallari_oku(&v["depends"]));
    Some(ModBilgi { id, ad, surum, saglar, bozar, istiyor, gerek })
}

/// {"sodium": "<=1.0", "x": ["1.0", "2.0"]} → (mod kimliği, kurallar)
fn kurallari_oku(v: &Value) -> Vec<(String, Vec<String>)> {
    let mut l = vec![];
    for (hedef, kural) in v.as_object().into_iter().flatten() {
        let kurallar: Vec<String> = match kural {
            Value::String(s) => vec![s.clone()],
            Value::Array(a) => a.iter().filter_map(|x| x.as_str().map(String::from)).collect(),
            _ => vec![],
        };
        if !kurallar.is_empty() {
            l.push((hedef.clone(), kurallar));
        }
    }
    l
}

/// Mod ve jar'ının içinde taşıdığı modların (kimlik, sürüm) listesi: Fabric onları da yükler
pub fn oku_tam(jar: &Path) -> Option<(ModBilgi, Vec<(String, String)>)> {
    let b = oku(jar)?;
    let mut ic = vec![];
    if let Ok(veri) = std::fs::read(jar) {
        ic_modlar(&veri, 0, &mut ic);
    }
    Some((b, ic))
}

fn ic_modlar(veri: &[u8], derinlik: u8, liste: &mut Vec<(String, String)>) {
    if derinlik > 3 {
        return;
    }
    let Ok(mut z) = zip::ZipArchive::new(std::io::Cursor::new(veri)) else { return };
    let ekler: Vec<String> = z.file_names().filter(|a| a.ends_with(".jar")).map(String::from).collect();
    for e in ekler {
        let mut ic = vec![];
        let okundu = z.by_name(&e).ok().is_some_and(|mut f| f.read_to_end(&mut ic).is_ok());
        if !okundu {
            continue;
        }
        let mut s = String::new();
        let var = zip::ZipArchive::new(std::io::Cursor::new(ic.as_slice()))
            .ok()
            .is_some_and(|mut y| y.by_name("fabric.mod.json").ok().is_some_and(|mut g| g.read_to_string(&mut s).is_ok()));
        if let Some(b) = var.then(|| cozumle(&s)).flatten() {
            for ek in b.saglar {
                liste.push((ek, b.surum.clone()));
            }
            liste.push((b.id, b.surum));
        }
        ic_modlar(&ic, derinlik + 1, liste);
    }
}

/// Kuralların (herhangi biri yeter) bu sürümle durumu. Anlayamadığımız bir yazım varsa None: o zaman moda dokunulmaz.
pub fn kural_durumu(kurallar: &[String], surum: &str) -> Option<bool> {
    let anlasilir = |k: &str| {
        k.split_whitespace().all(|t| {
            let d = t.trim_start_matches(['<', '>', '=', '~', '^']);
            d == "*" || d.is_empty() || surum_ayir(d, true).is_some()
        })
    };
    if kurallar.iter().any(|k| kural_tutar(k, surum)) {
        return Some(true);
    }
    (surum_ayir(surum, false).is_some() && kurallar.iter().all(|k| anlasilir(k))).then_some(false)
}

/// a, b'den daha yeni mi?
pub fn daha_yeni(a: &str, b: &str) -> bool {
    match (surum_ayir(a, false), surum_ayir(b, false)) {
        (Some(x), Some(y)) => karsilastir(&x, &y) == Ordering::Greater,
        _ => false,
    }
}

/* ---------- Fabric sürüm karşılaştırması ---------- */

#[derive(Debug, Clone, PartialEq)]
enum Parca {
    Sayi(u64),
    /// x, X ya da * (sadece kurallarda)
    Joker,
}

#[derive(Debug, Clone)]
struct Surum {
    parcalar: Vec<Parca>,
    on: Option<Vec<String>>,
}

/// "1.9.2", "0.9.3-beta.1", "0.166.2+26.3" gibi sürümler. Anlamsal sürüm değilse None
/// (o zaman sadece birebir eşitlik bakılır, Fabric de böyle yapar).
fn surum_ayir(s: &str, joker: bool) -> Option<Surum> {
    let s = s.split('+').next().unwrap_or("").trim();
    let (cekirdek, on) = match s.split_once('-') {
        Some((c, o)) => (c, Some(o)),
        None => (s, None),
    };
    if cekirdek.is_empty() {
        return None;
    }
    let mut parcalar = vec![];
    for p in cekirdek.split('.') {
        if joker && matches!(p, "x" | "X" | "*") {
            parcalar.push(Parca::Joker);
        } else if !p.is_empty() && p.bytes().all(|b| b.is_ascii_digit()) {
            parcalar.push(Parca::Sayi(p.parse().ok()?));
        } else {
            return None;
        }
    }
    // Jokerden sonra sayı gelemez (1.x.3 geçersiz)
    if let Some(i) = parcalar.iter().position(|p| *p == Parca::Joker) {
        if parcalar[i..].iter().any(|p| *p != Parca::Joker) {
            return None;
        }
    }
    let on = match on {
        // ">=1.21-": 1.21'in ön sürümleri de olur (boş ön sürüm hepsinden küçük)
        Some(o) if o.is_empty() => Some(vec![]),
        Some(o) => Some(o.split('.').map(String::from).collect()),
        None => None,
    };
    Some(Surum { parcalar, on })
}

fn sayi(p: &Parca) -> u64 {
    match p {
        Parca::Sayi(n) => *n,
        Parca::Joker => 0,
    }
}

fn karsilastir(a: &Surum, b: &Surum) -> Ordering {
    let n = a.parcalar.len().max(b.parcalar.len());
    for i in 0..n {
        let x = a.parcalar.get(i).map(sayi).unwrap_or(0);
        let y = b.parcalar.get(i).map(sayi).unwrap_or(0);
        match x.cmp(&y) {
            Ordering::Equal => {}
            o => return o,
        }
    }
    match (&a.on, &b.on) {
        (None, None) => Ordering::Equal,
        // Ön sürümsüz olan büyüktür: 1.0.0 > 1.0.0-beta
        (None, Some(_)) => Ordering::Greater,
        (Some(_), None) => Ordering::Less,
        (Some(x), Some(y)) => {
            for (p, q) in x.iter().zip(y.iter()) {
                let o = match (p.parse::<u64>(), q.parse::<u64>()) {
                    (Ok(m), Ok(n)) => m.cmp(&n),
                    (Ok(_), Err(_)) => Ordering::Less,
                    (Err(_), Ok(_)) => Ordering::Greater,
                    (Err(_), Err(_)) => p.cmp(q),
                };
                if o != Ordering::Equal {
                    return o;
                }
            }
            x.len().cmp(&y.len())
        }
    }
}

/// Bir sürüme 1 ekleyip sonrasını sıfırlar: ~1.2.3 → üst sınır 1.3, ^1.2.3 → 2
fn ust_sinir(v: &Surum, basamak: usize) -> Surum {
    let mut parcalar: Vec<Parca> = v.parcalar.iter().take(basamak + 1).cloned().collect();
    while parcalar.len() <= basamak {
        parcalar.push(Parca::Sayi(0));
    }
    parcalar[basamak] = Parca::Sayi(sayi(&parcalar[basamak]) + 1);
    // En küçük ön sürüm: üst sınırın ön sürümleri de dışarıda kalsın (^1.2 için 2.0.0-beta tutmaz)
    Surum { parcalar, on: Some(vec!["0".into()]) }
}

/// Tek bir terim: ">=1.2", "<=0.9.3-beta.1", "~1.2", "^1", "1.2.x", "*", "=1.0"
fn terim_tutar(terim: &str, surum: &str) -> bool {
    let terim = terim.trim();
    if terim.is_empty() || terim == "*" {
        return true;
    }
    let (op, deger) = ["<=", ">=", "<", ">", "=", "~", "^"]
        .iter()
        .find_map(|o| terim.strip_prefix(o).map(|d| (*o, d.trim())))
        .unwrap_or(("", terim));
    let (Some(v), Some(k)) = (surum_ayir(surum, false), surum_ayir(deger, true)) else {
        // Anlamsal sürüm değil: Fabric sadece eşitliğe bakar
        return matches!(op, "" | "=") && surum.trim() == deger;
    };
    // Joker (1.2.x): ilk jokere kadar olan basamaklar aynıysa tutar
    if let Some(j) = k.parcalar.iter().position(|p| *p == Parca::Joker) {
        let ayni = (0..j).all(|i| v.parcalar.get(i).map(sayi).unwrap_or(0) == sayi(&k.parcalar[i]));
        return match op {
            "" | "=" | "~" | "^" => ayni,
            _ => {
                let taban = Surum { parcalar: k.parcalar[..j].to_vec(), on: None };
                terim_karsilastir(op, &v, &taban)
            }
        };
    }
    match op {
        "~" => karsilastir(&v, &k) != Ordering::Less && karsilastir(&v, &ust_sinir(&k, 1)) == Ordering::Less,
        "^" => karsilastir(&v, &k) != Ordering::Less && karsilastir(&v, &ust_sinir(&k, 0)) == Ordering::Less,
        _ => terim_karsilastir(op, &v, &k),
    }
}

fn terim_karsilastir(op: &str, v: &Surum, k: &Surum) -> bool {
    let o = karsilastir(v, k);
    match op {
        "<=" => o != Ordering::Greater,
        ">=" => o != Ordering::Less,
        "<" => o == Ordering::Less,
        ">" => o == Ordering::Greater,
        _ => o == Ordering::Equal,
    }
}

/// Fabric kuralı: boşlukla ayrılmış terimlerin hepsi tutmalı (">=1.0 <2.0")
pub fn kural_tutar(kural: &str, surum: &str) -> bool {
    kural.split_whitespace().all(|t| terim_tutar(t, surum))
}

/* ---------- Çakışma denetimi ---------- */

/// Oyuna konmaması gereken jar'lar: (sıra, günlüğe yazılacak neden).
/// Çakışan ikiliden launcher'ın eklediği ve vazgeçilmesi en kolay olan çıkarılır: önce uyumsuzluğu
/// bildiren mod; karşısındaki ancak KCZ Optimizasyon modu ise (başka modlar ona bağlı değil) çıkarılır.
/// İkisi de oyuncunun ya da KCZ Client'ın ise dokunulmaz (Fabric'in hatası oyuncuya gösterilir).
pub fn cikarilacaklar(modlar: &[(PathBuf, Kaynak)]) -> Vec<(usize, String)> {
    let bilgiler: Vec<Option<ModBilgi>> = modlar.iter().map(|(y, _)| oku(y)).collect();
    cakismalari_bul(&bilgiler, &modlar.iter().map(|(_, k)| *k).collect::<Vec<_>>())
}

fn cakismalari_bul(bilgiler: &[Option<ModBilgi>], kaynaklar: &[Kaynak]) -> Vec<(usize, String)> {
    let mut cikan: Vec<(usize, String)> = vec![];
    let cikti = |c: &Vec<(usize, String)>, i: usize| c.iter().any(|(j, _)| *j == i);
    for (i, bilgi) in bilgiler.iter().enumerate() {
        let Some(b) = bilgi else { continue };
        for (hedef, kurallar) in &b.bozar {
            if cikti(&cikan, i) {
                break;
            }
            for (j, karsi) in bilgiler.iter().enumerate() {
                let Some(k) = karsi else { continue };
                if i == j || cikti(&cikan, j) || !(k.id == *hedef || k.saglar.contains(hedef)) {
                    continue;
                }
                if !kurallar.iter().any(|r| kural_tutar(r, &k.surum)) {
                    continue;
                }
                let neden = |kim: &ModBilgi| {
                    format!(
                        "{} {} ile {} {} birlikte çalışmıyor; bu açılışta {} konmadı.",
                        b.ad, b.surum, k.ad, k.surum, kim.ad
                    )
                };
                let birakilabilir = |x: usize| matches!(kaynaklar[x], Kaynak::Eklenti | Kaynak::Performans);
                // Karşıdaki moda başka bir mod bağlıysa (ör. Fabric API, Iris'in Sodium'u) o kalmalı
                let bagli = bilgiler.iter().enumerate().any(|(n, m)| {
                    n != j
                        && !cikti(&cikan, n)
                        && m.as_ref().is_some_and(|m| m.istiyor.iter().any(|x| *x == k.id || k.saglar.contains(x)))
                });
                if kaynaklar[j] == Kaynak::Performans && kaynaklar[i] != Kaynak::Performans && !bagli {
                    // Optimizasyon modu, oyuncunun ya da eklentinin istediği moddan önce gider
                    cikan.push((j, neden(k)));
                } else if birakilabilir(i) {
                    cikan.push((i, neden(b)));
                    break;
                } else {
                    crate::ortak::log(format!(
                        "Uyarı: {} {} ile {} {} birlikte çalışmıyor (ikisi de senin modun, dokunulmadı).",
                        b.ad, b.surum, k.ad, k.surum
                    ));
                }
            }
        }
    }
    // Launcher'ın eklediği mod başka bir modun farklı sürümünü istiyorsa (ör. Nvidium, Sodium 0.9.2 ister ama
    // oyuncuda 0.9.4 var) o da konmaz. Biri çıkınca ona bağlı olan için yeniden bakılır.
    loop {
        let uymayan = bilgiler.iter().enumerate().find_map(|(i, m)| {
            let b = m.as_ref()?;
            if cikti(&cikan, i) || !matches!(kaynaklar[i], Kaynak::Eklenti | Kaynak::Performans) {
                return None;
            }
            b.gerek.iter().find_map(|(hedef, kurallar)| {
                let mut veren = bilgiler
                    .iter()
                    .enumerate()
                    .filter(|(j, _)| !cikti(&cikan, *j))
                    .filter_map(|(_, k)| k.as_ref())
                    .filter(|k| k.id == *hedef || k.saglar.contains(hedef))
                    .peekable();
                let ilk = (*veren.peek()?).clone();
                veren
                    .all(|k| kural_durumu(kurallar, &k.surum) == Some(false))
                    .then(|| (i, format!("{} {}, {} {} ile çalışmıyor; bu açılışta {} konmadı.", b.ad, b.surum, ilk.ad, ilk.surum, b.ad)))
            })
        });
        match uymayan {
            Some(x) => cikan.push(x),
            None => break,
        }
    }
    cikan
}

/// Fabric'in "Incompatible mods found" yazısındaki birbirini tutmayan modlar: (kim, kiminle)
pub fn hatadaki_ciftler(metin: &str) -> Vec<(String, String)> {
    static R: std::sync::LazyLock<regex::Regex> = std::sync::LazyLock::new(|| {
        regex::Regex::new(r"[Mm]od '([^'\n]+)' \([^)\n]*\)[^\n]*? (?:requires|is incompatible with) [^\n]*? of (?:mod )?'([^'\n]+)'[^,\n]*, (?:but only the wrong|yet a conflicting)").unwrap()
    });
    let mut l: Vec<(String, String)> = vec![];
    for c in R.captures_iter(metin) {
        let cift = (c[1].to_string(), c[2].to_string());
        if !l.contains(&cift) && l.len() < 6 {
            l.push(cift);
        }
    }
    l
}

#[cfg(test)]
mod testler {
    use super::*;

    #[test]
    fn fabric_hata_yazisi() {
        let m = "\t - Mod 'Nvidium' (nvidium) 0.4.4-beta6-26.2 requires version 0.9.1 or version 0.9.2 of mod 'Sodium' (sodium), but only the wrong version is present: 0.9.4+mc26.2!\n\
                 \t - Mod 'Sodium' (sodium) 0.9.4+mc26.2 is incompatible with version 1.11.4 or earlier of mod 'Iris' (iris), yet a conflicting version is present: 1.11.4+mc26.2!";
        let c = |a: &str, b: &str| (a.to_string(), b.to_string());
        assert_eq!(hatadaki_ciftler(m), vec![c("Nvidium", "Sodium"), c("Sodium", "Iris")]);
    }

    #[test]
    fn surum_karsilastirma() {
        let k = |a: &str, b: &str| karsilastir(&surum_ayir(a, false).unwrap(), &surum_ayir(b, false).unwrap());
        assert_eq!(k("0.9.2", "0.9.3-beta.1"), Ordering::Less);
        assert_eq!(k("0.9.3", "0.9.3-beta.1"), Ordering::Greater);
        assert_eq!(k("0.9.3-beta.2", "0.9.3-beta.1"), Ordering::Greater);
        assert_eq!(k("0.9.3-beta.10", "0.9.3-beta.9"), Ordering::Greater);
        assert_eq!(k("1.0", "1.0.0"), Ordering::Equal);
        assert_eq!(k("0.9.2+mc26.3", "0.9.2"), Ordering::Equal);
        assert_eq!(k("0.166.2+26.3", "0.145.2"), Ordering::Greater);
    }

    #[test]
    fn kurallar() {
        // Hatadaki durum: More Culling 1.9.2 "sodium <=0.9.3-beta.1" der, kurulu Sodium 0.9.2+mc26.3
        assert!(kural_tutar("<=0.9.3-beta.1", "0.9.2+mc26.3"));
        assert!(!kural_tutar("<=0.9.3-beta.1", "0.9.3"));
        // 1.9.1'in kuralı 0.9.2 ile sorun değil
        assert!(!kural_tutar("<=0.6.6", "0.9.2+mc26.3"));
        assert!(!kural_tutar("<=0.145.2", "0.166.2+26.3"));
        assert!(kural_tutar("*", "1.0"));
        assert!(kural_tutar(">=1.0 <2.0", "1.5"));
        assert!(!kural_tutar(">=1.0 <2.0", "2.0"));
        assert!(kural_tutar("~1.2.3", "1.2.9"));
        assert!(!kural_tutar("~1.2.3", "1.3.0"));
        assert!(kural_tutar("^1.2", "1.9"));
        assert!(!kural_tutar("^1.2", "2.0.0-beta.1"));
        assert!(kural_tutar("1.2.x", "1.2.7"));
        assert!(!kural_tutar("1.2.x", "1.3"));
        assert!(kural_tutar("1.0", "1.0.0"));
        assert!(kural_tutar("abc", "abc"));
        assert!(!kural_tutar("<abc", "abc"));
    }

    fn mod_(id: &str, surum: &str, bozar: &[(&str, &str)]) -> Option<ModBilgi> {
        Some(ModBilgi {
            id: id.into(),
            ad: id.into(),
            surum: surum.into(),
            saglar: vec![],
            bozar: bozar.iter().map(|(h, k)| (h.to_string(), vec![k.to_string()])).collect(),
            istiyor: vec![],
            gerek: vec![],
        })
    }

    #[test]
    fn shader_ile_more_culling() {
        let bilgiler = vec![
            mod_("iris", "1.11.7+mc26.3", &[]),
            mod_("sodium", "0.9.2+mc26.3", &[]),
            mod_("moreculling", "1.9.2", &[("sodium", "<=0.9.3-beta.1"), ("fabric-api", "<=0.145.2")]),
            mod_("fabric-api", "0.166.2+26.3", &[]),
        ];
        let k = [Kaynak::Eklenti, Kaynak::Eklenti, Kaynak::Performans, Kaynak::Cekirdek];
        let c = cakismalari_bul(&bilgiler, &k);
        assert_eq!(c.len(), 1);
        assert_eq!(c[0].0, 2, "More Culling çıkmalı, Sodium kalmalı");
    }

    #[test]
    fn shader_kapaliyken_dokunulmaz() {
        let bilgiler = vec![
            mod_("moreculling", "1.9.2", &[("sodium", "<=0.9.3-beta.1")]),
            mod_("fabric-api", "0.166.2+26.3", &[]),
        ];
        assert!(cakismalari_bul(&bilgiler, &[Kaynak::Performans, Kaynak::Cekirdek]).is_empty());
    }

    #[test]
    fn oyuncunun_modu_optimizasyonu_bozarsa_optimizasyon_gider() {
        let bilgiler = vec![mod_("benim", "1.0", &[("lithium", "*")]), mod_("lithium", "0.26.4", &[])];
        let c = cakismalari_bul(&bilgiler, &[Kaynak::Kullanici, Kaynak::Performans]);
        assert_eq!(c.iter().map(|x| x.0).collect::<Vec<_>>(), vec![1]);
    }

    #[test]
    fn baska_modun_istedigi_optimizasyon_modu_kalir() {
        // Oyuncunun modu cloth-config'i bozuyor ama More Culling ona muhtaç: cloth-config gitmez
        let mut mc = mod_("moreculling", "1.9.1", &[]).unwrap();
        mc.istiyor = vec!["cloth-config".into()];
        let bilgiler = vec![mod_("benim", "1.0", &[("cloth-config", "*")]), mod_("cloth-config", "26.3", &[]), Some(mc)];
        let c = cakismalari_bul(&bilgiler, &[Kaynak::Kullanici, Kaynak::Performans, Kaynak::Performans]);
        assert!(c.is_empty());
    }

    #[test]
    fn iki_oyuncu_modu_dokunulmaz() {
        let bilgiler = vec![mod_("a", "1.0", &[("b", "*")]), mod_("b", "1.0", &[])];
        assert!(cakismalari_bul(&bilgiler, &[Kaynak::Kullanici, Kaynak::Kullanici]).is_empty());
    }

    #[test]
    fn saglanan_kimlik() {
        let mut b = mod_("embeddium", "1.0", &[]).unwrap();
        b.saglar = vec!["sodium".into()];
        let bilgiler = vec![mod_("x", "1.0", &[("sodium", "*")]), Some(b)];
        assert_eq!(cakismalari_bul(&bilgiler, &[Kaynak::Eklenti, Kaynak::Kullanici]).len(), 1);
    }

    #[test]
    fn istedigi_surum_olmayan_eklenti_konmaz() {
        let mut n = mod_("nvidium", "0.4.4-beta6", &[]).unwrap();
        n.gerek = vec![("sodium".into(), vec!["0.9.1".into(), "0.9.2".into()])];
        let b = |s: &str| vec![mod_("sodium", s, &[]), Some(n.clone())];
        assert_eq!(cakismalari_bul(&b("0.9.4+mc26.2"), &[Kaynak::Kullanici, Kaynak::Eklenti]).len(), 1);
        assert!(cakismalari_bul(&b("0.9.2+mc26.2"), &[Kaynak::Kullanici, Kaynak::Eklenti]).is_empty());
        assert!(cakismalari_bul(&b("0.9.4+mc26.2"), &[Kaynak::Kullanici, Kaynak::Kullanici]).is_empty());
    }

    #[test]
    fn kural_durumlari() {
        let k = |a: &[&str], s: &str| kural_durumu(&a.iter().map(|x| x.to_string()).collect::<Vec<_>>(), s);
        assert_eq!(k(&["0.9.1", "0.9.2"], "0.9.4+mc26.2"), Some(false));
        assert_eq!(k(&["0.9.1", "0.9.2"], "0.9.2+mc26.2"), Some(true));
        assert_eq!(k(&[">=26.2-"], "26.2"), Some(true));
        assert_eq!(k(&[">=1.21- <1.21.2"], "1.21.4"), Some(false));
        assert_eq!(k(&["bilinmez-yazim"], "1.0"), None);
        assert_eq!(k(&["*"], "abc"), Some(true));
        assert!(daha_yeni("0.9.4+mc26.2", "0.9.2+mc26.2"));
    }

    #[test]
    fn json_cozumleme() {
        let m = cozumle(
            "{\"schemaVersion\":1,\"id\":\"moreculling\",\"version\":\"1.9.2\",\"name\":\"More Culling\",\
             \"description\":\"satir\nsonu\",\"breaks\":{\"sodium\":\"<=0.9.3-beta.1\",\"x\":[\"1.0\",\"2.0\"]},\
             \"depends\":{\"cloth-config\":\">=16.0.0\"}}",
        )
        .unwrap();
        assert_eq!(m.ad, "More Culling");
        assert_eq!(m.bozar.len(), 2);
        assert_eq!(m.istiyor, vec!["cloth-config".to_string()]);
    }
}
