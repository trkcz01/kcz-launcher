// Launcher ayarları: kullanıcı klasöründe ayarlar.json (eski sürümle aynı dosya ve biçim).
use crate::ortak::*;
use regex::Regex;
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::collections::BTreeMap;
use std::sync::{LazyLock, Mutex};

#[derive(Serialize, Deserialize, Clone, Debug, Default)]
pub struct Skin {
    #[serde(default)]
    pub ad: String,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub url: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub dosya: Option<String>,
    #[serde(default)]
    pub ince: bool,
}

#[derive(Serialize, Deserialize, Clone, Debug, Default)]
pub struct SunucuProfili {
    #[serde(default)]
    pub surum: String,
    #[serde(default)]
    pub yukleyici: String,
}

#[derive(Serialize, Deserialize, Clone, Debug, Default)]
pub struct Profil {
    #[serde(default)]
    pub id: String,
    #[serde(default)]
    pub ad: String,
    #[serde(default)]
    pub ikon: String,
    #[serde(default)]
    pub surum: String,
    #[serde(default)]
    pub yukleyici: String,
    /// Mod paketinden (Modrinth) kurulduysa paketin bilgisi (bkz. modpaket.rs)
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub paket: Option<PaketBilgi>,
}

#[derive(Serialize, Deserialize, Clone, Debug, Default)]
pub struct PaketBilgi {
    /// Modrinth proje kimliği
    #[serde(default)]
    pub proje: String,
    #[serde(default)]
    pub slug: String,
    /// Paketin kurulan sürümü (ör. 7.2.0)
    #[serde(default)]
    pub surum: String,
    /// Paketin simgesi (sadece cdn.modrinth.com)
    #[serde(default)]
    pub ikon: String,
    /// Kurulan sürümün Modrinth kimliği (güncelleme denetimi; eski kurulumlarda boş)
    #[serde(default, rename = "surumId")]
    pub surum_id: String,
}

/// KCZ Client (oyun içi menü) ayarları. Oyundaki config/kcz-client.json ile eşitlenir.
#[derive(Serialize, Deserialize, Clone, Debug)]
#[serde(rename_all = "camelCase", default)]
pub struct Istemci {
    pub acik: bool,
    pub zoom: bool,
    pub zoom_kat: f32,
    /// C'ye basınca ilk yakınlaşma (tekerlekle zoom_kat'a kadar çıkılır)
    pub zoom_baslangic: f32,
    pub fps: bool,
    pub ping: bool,
    pub tuslar: bool,
    pub koordinat: bool,
    pub zirh: bool,
    pub iksir: bool,
    pub cps: bool,
    pub eldeki: bool,
    pub ok_sayisi: bool,
    pub totem: bool,
    pub hiz: bool,
    pub saat: bool,
    pub surekli_kos: bool,
    pub egilme_tut: bool,
    /// Komut çarkı: oyunda G basılı tutulunca açılır (komutlar oyun içinden düzenlenir)
    pub komut_carki: bool,
    pub nisangah: bool,
    /// Oyunda F2 ile alınan ekran görüntüsü panoya da kopyalanır
    pub ss_panoya: bool,
    /// Modlar > Shader'dan indirilen ve seçilen shader paketi (shaderpacks'teki dosya adı).
    /// shader açıksa oyun Iris + Sodium ile açılır (launcher kendisi kurar).
    pub shader_paketi: Option<String>,
    pub konum: String,
    pub shader: bool,
    pub sesli_sohbet: bool,
    /// Bobby: sunucunun görüş mesafesinden uzağı göster (gezilen chunk'lar hatırlanır)
    pub uzak_gorus: bool,
    /// KCZ yakınlık sesli sohbeti (sunucuya mod gerekmez)
    pub yakin_ses: bool,
    /// Sesli sohbette sadece arkadaşlara bağlan (IP adresi yabancılara gitmesin)
    pub ses_sadece_arkadas: bool,
    /// Arkadaş oyuna girince bildir (launcher ve oyun)
    pub arkadas_bildirim: bool,
    /// Aynı anda en çok kaç pet çizilir (en yakındakiler)
    pub pet_siniri: u32,
    /// Oyunun belleğini (RAM) bilgisayarın belleğine göre launcher seçer
    pub otomatik_ram: bool,
    /// Tek oyunculuda hızlı chunk yükleme (C2ME, deneysel)
    pub hizli_dunya: bool,
    /// FPS düşünce görüş mesafesi kendiliğinden kısılır, düzelince geri gelir (KCZ Client)
    pub akilli_gorus: bool,
    /// Sandık ve tabelaları hızlı çizer (Enhanced Block Entities, Fabric/Quilt)
    pub blok_hizli: bool,
    /// Ekrandaki yazı ve göstergeleri daha seyrek çizer (Exordium, Fabric/Quilt)
    pub arayuz_hizli: bool,
    /// Işık hesabını hızlandırır (ScalableLux, deneysel)
    pub isik_hizli: bool,
    /// NVIDIA kartlarda Sodium'un çizimini hızlandırır (Nvidium; sadece NVIDIA kartta kurulur)
    pub nvidium: bool,
    /// Sunucu şifresi (/login) hatırlansın, aynı sunucuda otomatik girilsin (sifre.rs)
    pub sifre_hatirla: bool,
    /// Sessiz giriş: şifre kayıtlıysa sunucunun giriş mesajları giriş bitene kadar gizlenir
    pub sifre_sessiz: bool,
    pub kayit: bool,
    /// Tek oyunculu dünyana davet: e4mc dünyaya internet adresi verir, arkadaş sunucu olmadan girer
    pub dunya_davet: bool,
    pub arkaplan_fps: bool,
    /// Esc menüsünün arkasındaki bulanıklık kapalı (menü açılırken takılmayı azaltır)
    pub bulaniklik_kapali: bool,
    /// Düşük sistem: zayıf bilgisayarlarda FPS için kısılanlar (ayrıntıları oyundaki KCZ Menü'de)
    pub dusuk_sistem: bool,
    /// Güçlü sistem: kenar yumuşatma, keskinleştirme gibi görüntü iyileştirmeleri
    pub guclu_sistem: bool,
    /// Alt-Tab yapınca oyun duraklamasın (Esc menüsü ve tek oyunculu kayıt donması olmaz)
    pub alttab_durdurma_kapali: bool,
    /// Tam ekran çerçevesiz pencere olur (Alt-Tab'da ekran modu değişmez)
    pub kenarliksiz: bool,
    /// Akıllı FPS sınırı: "kapali", "hz" (ekranın Hz'i), "pil" (pil tasarrufu); menüde ve AFK'de de kısar
    pub akilli_fps: String,
    /// Oyun sırasında FPS ve takılma ölçümü (oyun sonunda özet için)
    pub olcum: bool,
}

impl Default for Istemci {
    fn default() -> Self {
        Istemci {
            acik: true,
            zoom: true,
            zoom_kat: 4.0,
            zoom_baslangic: 3.0,
            fps: true,
            ping: true,
            tuslar: false,
            koordinat: false,
            zirh: false,
            iksir: false,
            cps: false,
            eldeki: false,
            ok_sayisi: false,
            totem: false,
            hiz: false,
            saat: false,
            surekli_kos: false,
            egilme_tut: false,
            komut_carki: true,
            nisangah: false,
            ss_panoya: true,
            shader_paketi: None,
            konum: "sol-ust".into(),
            shader: false,
            sesli_sohbet: false,
            uzak_gorus: false,
            yakin_ses: false,
            ses_sadece_arkadas: true,
            arkadas_bildirim: true,
            pet_siniri: 8,
            otomatik_ram: true,
            hizli_dunya: false,
            akilli_gorus: true,
            blok_hizli: true,
            arayuz_hizli: true,
            isik_hizli: false,
            nvidium: true,
            sifre_hatirla: true,
            sifre_sessiz: true,
            kayit: false,
            dunya_davet: true,
            arkaplan_fps: true,
            bulaniklik_kapali: true,
            dusuk_sistem: false,
            guclu_sistem: false,
            alttab_durdurma_kapali: true,
            kenarliksiz: true,
            akilli_fps: "kapali".into(),
            olcum: true,
        }
    }
}

#[derive(Serialize, Deserialize, Clone, Debug)]
pub struct Pencere {
    pub w: u32,
    pub h: u32,
}

#[derive(Serialize, Deserialize, Clone, Debug)]
#[serde(rename_all = "camelCase", default)]
pub struct Ayarlar {
    pub mc_surum: String,
    pub ram: u32,
    pub yukleyici: String,
    pub oyun_acilinca_gizle: bool,
    pub tema: String,
    pub vurgu: String,
    pub saydamlik: u32,
    /// Sol üstteki tema maskotu (Enderman, Ghast, Creeper, yarasa, kedi); oyun içi menüde de görünür
    pub maskot: bool,
    /// Siyah temanın arka plan rengi ("Tema rengi"): siyah, gri (eski Gri teması görünümü), lacivert…
    /// Boşsa duzelt() karar verir (eski ayarlarda alan yok: Gri teması seçenler gri, diğerleri siyah)
    pub tema_rengi: String,
    pub secili_sunucu: String,
    pub skinler: Vec<Skin>,
    /// Vitrinden kaldırılan skinler (hesap geçmişi, Minecraft Launcher kütüphanesi, hazır KCZ skinleri)
    pub gizli_skinler: Vec<String>,
    pub sunucu_profilleri: BTreeMap<String, SunucuProfili>,
    pub pencere: Pencere,
    pub profiller: Vec<Profil>,
    pub secili_profil: String,
    pub aktif_secim: String,
    pub sol_sekme: String,
    // Performans
    pub hafif_mod: bool,
    /// Sodium (Fabric/Quilt): görüntü motorunu hızlandırır, Video Ayarları ekranı oyununki kalır
    pub sodium: bool,
    pub ekran_karti: bool,
    pub guc_plani: bool,
    pub java_ayar: bool,
    pub oncelik: bool,
    pub performans_seviye: String,
    /// İlk açılıştaki sistem taraması zayıf (Düşük / Çok düşük) dedi mi? (None: henüz taranmadı)
    pub sistem_zayif: Option<bool>,
    // KCZ Client ve kolaylıklar
    pub istemci: Istemci,
    pub tepsiye_kucult: bool,
    /// Oyun açıkken launcher arayüzünü tamamen kapat (bellek oyuna kalsın);
    /// oyun kapanınca geri açılır. Düşük/Orta hazır ayarı açar.
    pub launcher_uyusun: bool,
    /// İsimsiz kullanım sayımı (rastgele kurulum kimliği, sürüm, işletim sistemi)
    pub istatistik_gonder: bool,
    /// Sayım ve durum paylaşımı kullanıcıya soruldu mu? Sorulana kadar ikisi de kapalı sayılır
    pub izin_soruldu: bool,
    /// Arkadaşlar (Minecraft adları)
    pub arkadaslar: Vec<String>,
    /// Arkadaşlarım çevrimiçi olduğumu ve hangi sunucuda oynadığımı görebilsin
    pub durum_paylas: bool,
    /// Oyun açıkken Discord'da "Minecraft oynuyor" durumu
    pub discord_durum: bool,
    pub dunya_yedek: bool,
    /// Bir kerelik geçişler: 1 = "Yüksek ayarda launcher oyun açıkken görünür" (11-28) uygulandı
    #[serde(default)]
    pub launcher_gecis: u32,
    /// Java 25 hızlandırmaları: sıkıştırılmış nesne başlıkları, AOT önbelleği, güçlü bilgisayarda ZGC.
    /// Oyun bunlarla açılamazsa launcher kendiliğinden kapatır.
    pub java_yeni: bool,
    /// Oyunu hibrit işlemcide güçlü (P), AMD X3D'de büyük önbellekli çekirdeklere yönlendir
    pub guclu_cekirdek: bool,
    /// Launcher boştayken oyun dosyalarını önceden belleğe al (daha hızlı açılış)
    pub dosya_isit: bool,
    /// Oyun kapanınca performans özeti göster
    pub performans_ozeti: bool,
    /// Arayüz dili: "tr", "en", "az", "de" ya da "" (ilk açılışta bilgisayarın diline göre seçilir)
    pub dil: String,
    /// Her oyundan sonra ölçüme göre ayarları küçük adımlarla düzelt (otoayar.rs)
    pub otomatik_ayar: bool,
    /// Otomatik ayarın hafızası: tavan görüş, son yazılan değerler, iyi oyun serisi, bekleme
    pub oto_durum: serde_json::Value,
    /// Klip kaydı (geçmiş kaydı): oyun açıkken son N sn hep tutulur, oyunda F8 ile kaydedilir (klip.rs).
    /// Sistem seviyesine göre (klip_seviye): Yüksek'te varsayılan açık, Orta'da kapalı (açılabilir),
    /// Düşük / Çok düşük'te kilitli kapalı. Kullanıcı kendisi seçtiyse (klip_secim) seçimi geçerli.
    pub klip: bool,
    /// Kullanıcı klip kaydını kendisi açtı/kapattı mı (yoksa seviyeye göre varsayılan uygulanır)
    pub klip_secim: bool,
    /// Kaç saniye (15 / 30 / 60; Yüksek seviyede 120 de)
    pub klip_sure: u32,
    /// Oyunun sesi de kaydedilsin
    pub klip_ses: bool,
    /// Görüntü kalitesi: "kucuk", "normal", "yuksek"
    pub klip_kalite: String,
    /// 30 ya da 60
    pub klip_fps: u32,
    /// "ekran" (ekranın kendi çözünürlüğü), "1080", "720"
    pub klip_boyut: String,
    /// Oyun sesinin seviyesi (0..2, 1 = olduğu gibi)
    pub klip_oyun_ses: f32,
    /// Mikrofon da kaydedilsin
    pub klip_mik: bool,
    /// Mikrofonun seviyesi (0..2)
    pub klip_mik_ses: f32,
    /// Mikrofon (Windows ses aygıtı kimliği; boş = varsayılan mikrofon)
    pub klip_mik_cihaz: String,
    /// KCZ sesli sohbetinde konuşan arkadaşların sesi de klibe girsin
    pub klip_arkadas: bool,
    /// Sistem taramasının bulduğu seviye ("cokdusuk", "dusuk", "orta", "yuksek" ya da "")
    pub sistem_seviye: String,
}

impl Default for Ayarlar {
    fn default() -> Self {
        Ayarlar {
            mc_surum: "26.2".into(),
            ram: 4,
            yukleyici: "fabric".into(),
            oyun_acilinca_gizle: true,
            // "gri" artık ayrı tema değil: duzelt() yeni kurulumu da Siyah + gri tema rengine çevirir
            // (eski varsayılan görünüm aynen kalır)
            tema: "gri".into(),
            vurgu: "#a1a1aa".into(),
            saydamlik: 1,
            maskot: true,
            tema_rengi: String::new(),
            secili_sunucu: String::new(),
            skinler: vec![],
            gizli_skinler: vec![],
            sunucu_profilleri: BTreeMap::new(),
            pencere: Pencere { w: 1100, h: 680 },
            profiller: vec![],
            secili_profil: String::new(),
            aktif_secim: "sunucu".into(),
            sol_sekme: "sunucu".into(),
            hafif_mod: true,
            sodium: true,
            ekran_karti: true,
            guc_plani: false,
            java_ayar: true,
            oncelik: false,
            performans_seviye: String::new(),
            sistem_zayif: None,
            istemci: Istemci::default(),
            tepsiye_kucult: true,
            launcher_uyusun: false,
            istatistik_gonder: false,
            izin_soruldu: false,
            arkadaslar: vec![],
            durum_paylas: false,
            discord_durum: true,
            dunya_yedek: true,
            // 0: ilk yüklemede duzelt() geçişi uygular ve 1 yapar (yeni kurulumda hiçbir şey değişmez)
            launcher_gecis: 0,
            java_yeni: true,
            guclu_cekirdek: true,
            dosya_isit: true,
            performans_ozeti: true,
            dil: String::new(),
            otomatik_ayar: true,
            oto_durum: serde_json::Value::Null,
            klip: false,
            klip_secim: false,
            klip_sure: 30,
            klip_ses: true,
            klip_kalite: "normal".into(),
            klip_fps: 60,
            klip_boyut: "ekran".into(),
            klip_oyun_ses: 1.0,
            klip_mik: false,
            klip_mik_ses: 1.0,
            klip_mik_cihaz: String::new(),
            klip_arkadas: true,
            sistem_seviye: String::new(),
        }
    }
}

const YUKLEYICILER: [&str; 5] = ["vanilla", "fabric", "quilt", "forge", "neoforge"];
const IKONLAR: [&str; 18] = [
    "yildiz", "simsek", "kalp", "alev", "kalkan", "tac", "kristal", "roket", "yaprak", "ay", "dag", "kup", "kupa", "kar", "gezegen",
    "kilic", "oyun", "portal",
];

static SURUM_RE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^[A-Za-z0-9._-]{1,40}$").unwrap());
static RENK_RE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^#[0-9a-fA-F]{6}$").unwrap());

/// Siyah temanın "Tema rengi" seçenekleri: (kimlik, oyun içi menü zemini, zemin2). Arayüzdeki
/// TEMA_RENKLERI ile aynı sırada ve aynı renklerde. "gri" = eski Gri teması (oyuna "gri" diye gider).
pub const TEMA_RENKLERI: &[(&str, &str, &str)] = &[
    ("siyah", "#0a0a0a", "#000000"),
    ("gri", "#232328", "#0d0d10"),
    ("lacivert", "#151b42", "#05071a"),
    ("mavi", "#0e2a4d", "#030c19"),
    ("petrol", "#0c3034", "#021214"),
    ("yesil", "#13321f", "#04120a"),
    ("mor", "#281444", "#0b0517"),
    ("gul", "#3b1131", "#140410"),
    ("bordo", "#3e0e19", "#140306"),
    ("kizil", "#430d0b", "#160302"),
    ("kahve", "#352310", "#120a04"),
    ("kehribar", "#3d2a08", "#140d02"),
];
static SKIN_URL_RE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^https?://textures\.minecraft\.net/texture/[0-9a-f]+$").unwrap());
static SKIN_DOSYA_RE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"^[0-9a-f]{16}\.png$").unwrap());

fn kes(s: &str, n: usize) -> String {
    s.chars().take(n).collect()
}

pub fn surum_gecerli(s: &str) -> bool {
    SURUM_RE.is_match(s)
}

fn duzelt(mut t: Ayarlar) -> Ayarlar {
    let v = Ayarlar::default();
    // 11-28: Yüksek hazır ayarda launcher oyun açıkken görünür kalsın (eskiden elle açılmış uyku modu kapanır, bir kere)
    if t.launcher_gecis < 1 {
        if t.performans_seviye == "yuksek" {
            t.launcher_uyusun = false;
            t.oyun_acilinca_gizle = false;
        }
        t.launcher_gecis = 1;
    }
    // 12-16: Otomatik RAM geldi. RAM'i elle değiştirmiş olan (4'ten farklı) kendi seçimini korur, bir kere
    if t.launcher_gecis < 2 {
        if t.ram != 4 {
            t.istemci.otomatik_ram = false;
        }
        t.launcher_gecis = 2;
    }
    // Eski sürümlerde ikisi de sormadan açıktı: kullanıcı seçene kadar kapalı
    if !t.izin_soruldu {
        t.istatistik_gonder = false;
        t.durum_paylas = false;
    }
    t.mc_surum = t.mc_surum.trim().to_string();
    if t.mc_surum.is_empty() {
        t.mc_surum = v.mc_surum.clone();
    }
    t.ram = t.ram.clamp(2, 16);
    if !YUKLEYICILER.contains(&t.yukleyici.as_str()) {
        t.yukleyici = "fabric".into();
    }
    if !["", "tr", "en", "az", "de"].contains(&t.dil.as_str()) {
        t.dil = String::new();
    }
    // 12-08: klip kaydı seviyeye göre varsayılan alır. Daha önce elle açılmışsa (eski varsayılan kapalıydı)
    // kullanıcının seçimi sayılır (bir kere).
    if t.launcher_gecis < 2 {
        if t.klip {
            t.klip_secim = true;
        }
        t.launcher_gecis = 2;
    }
    // 12-19: Performans teması Siyah gibi oldu: eski yeşil vurgusu beyaza döner, bir kere (sonra yeşil seçilebilir)
    if t.launcher_gecis < 3 {
        if t.tema == "performans" && t.vurgu.eq_ignore_ascii_case("#22c55e") {
            t.vurgu = "#fafafa".into();
        }
        t.launcher_gecis = 3;
    }
    if !["", "cokdusuk", "dusuk", "orta", "yuksek"].contains(&t.sistem_seviye.as_str()) {
        t.sistem_seviye = String::new();
    }
    let seviye = t.klip_seviye();
    if seviye == "dusuk" {
        // Zayıf bilgisayarda geçmiş kaydı kilitli
        t.klip = false;
    } else if !t.klip_secim {
        t.klip = seviye == "yuksek";
    }
    let sureler: &[u32] = if seviye == "yuksek" { &[15, 30, 60, 120] } else { &[15, 30, 60] };
    if !sureler.contains(&t.klip_sure) {
        t.klip_sure = if t.klip_sure > 60 { 60 } else { 30 };
    }
    if !["kucuk", "normal", "yuksek"].contains(&t.klip_kalite.as_str()) {
        t.klip_kalite = "normal".into();
    }
    if t.klip_fps != 30 && t.klip_fps != 60 {
        t.klip_fps = 60;
    }
    if !["ekran", "1080", "720"].contains(&t.klip_boyut.as_str()) {
        t.klip_boyut = "ekran".into();
    }
    for s in [&mut t.klip_oyun_ses, &mut t.klip_mik_ses] {
        *s = if s.is_finite() { s.clamp(0.0, 2.0) } else { 1.0 };
    }
    t.klip_mik_cihaz = kes(&t.klip_mik_cihaz, 300);
    if !["kapali", "hz", "pil"].contains(&t.istemci.akilli_fps.as_str()) {
        t.istemci.akilli_fps = "kapali".into();
    }
    // Kaldırılan End / Nether / Dünya temaları: karakterleri Gece / Sinema / Cam'a taşındı, seçenler oraya geçer
    // (vurgu rengi eski temanın kendi rengiyse yenisininkiyle değişir; kullanıcı kendisi seçtiyse kalır)
    let tasinan = match t.tema.as_str() {
        "end" => Some(("gece", "#c084fc", "#a78bfa")),
        "nether" => Some(("sinema", "#f97316", "#ff7a1a")),
        "dunya" => Some(("cam", "#4ade80", "#fbd786")),
        _ => None,
    };
    if let Some((yeni, eski_vurgu, yeni_vurgu)) = tasinan {
        t.tema = yeni.into();
        if t.vurgu.eq_ignore_ascii_case(eski_vurgu) {
            t.vurgu = yeni_vurgu.into();
        }
    }
    // 12-07: Gri teması kalktı → Siyah + "gri" tema rengi (görünüm aynı: kedi, yağmur, gri vurgu)
    if t.tema == "gri" {
        t.tema = "siyah".into();
        if t.tema_rengi.is_empty() {
            t.tema_rengi = "gri".into();
        }
    }
    if !["siyah", "performans", "sade", "cam", "sinema", "gece"].contains(&t.tema.as_str()) {
        t.tema = "siyah".into();
        t.tema_rengi = "gri".into();
    }
    if !TEMA_RENKLERI.iter().any(|(id, ..)| *id == t.tema_rengi) {
        t.tema_rengi = "siyah".into();
    }
    t.vurgu = if RENK_RE.is_match(&t.vurgu) {
        t.vurgu.to_lowercase()
    } else {
        v.vurgu.clone()
    };
    if t.saydamlik > 3 {
        t.saydamlik = 1;
    }
    t.secili_sunucu = kes(&t.secili_sunucu, 300);
    t.skinler = t
        .skinler
        .into_iter()
        .filter_map(|s| {
            let ad = kes(if s.ad.is_empty() { "Skin" } else { &s.ad }, 24);
            if let Some(u) = s.url.as_ref().filter(|u| SKIN_URL_RE.is_match(u)) {
                return Some(Skin {
                    ad,
                    url: Some(u.replacen("http:", "https:", 1)),
                    dosya: None,
                    ince: s.ince,
                });
            }
            if let Some(d) = s.dosya.as_ref().filter(|d| SKIN_DOSYA_RE.is_match(d)) {
                return Some(Skin {
                    ad,
                    url: None,
                    dosya: Some(d.clone()),
                    ince: s.ince,
                });
            }
            None
        })
        .take(30)
        .collect();
    t.sunucu_profilleri = t
        .sunucu_profilleri
        .into_iter()
        .filter(|(adres, p)| adres.len() <= 300 && SURUM_RE.is_match(p.surum.trim()))
        .map(|(adres, p)| {
            let y = if ["fabric", "quilt", "forge", "neoforge"].contains(&p.yukleyici.as_str()) {
                p.yukleyici
            } else {
                "fabric".into()
            };
            (
                adres,
                SunucuProfili {
                    surum: p.surum.trim().to_string(),
                    yukleyici: y,
                },
            )
        })
        .collect();
    t.profiller = t
        .profiller
        .into_iter()
        .filter_map(|p| {
            let id: String = p.id.chars().filter(|c| c.is_ascii_alphanumeric()).take(16).collect();
            let surum = p.surum.trim().to_string();
            if id.is_empty() || !SURUM_RE.is_match(&surum) {
                return None;
            }
            let ad = kes(p.ad.trim(), 32);
            Some(Profil {
                id,
                ad: if ad.is_empty() { "Profil".into() } else { ad },
                ikon: if IKONLAR.contains(&p.ikon.as_str()) { p.ikon } else { "kup".into() },
                surum,
                yukleyici: if YUKLEYICILER.contains(&p.yukleyici.as_str()) {
                    p.yukleyici
                } else {
                    "vanilla".into()
                },
                paket: p
                    .paket
                    .map(|k| PaketBilgi {
                        proje: k.proje.chars().filter(|c| c.is_ascii_alphanumeric()).take(16).collect(),
                        slug: k.slug.chars().filter(|c| c.is_ascii_alphanumeric() || "-_".contains(*c)).take(64).collect(),
                        surum: kes(k.surum.trim(), 32),
                        ikon: if k.ikon.starts_with("https://cdn.modrinth.com/") && k.ikon.len() <= 300 { k.ikon } else { String::new() },
                        surum_id: k.surum_id.chars().filter(|c| c.is_ascii_alphanumeric()).take(16).collect(),
                    })
                    .filter(|k| !k.proje.is_empty()),
            })
        })
        .take(50)
        .collect();
    t.secili_profil = kes(&t.secili_profil, 16);
    if t.aktif_secim != "profil" {
        t.aktif_secim = "sunucu".into();
    }
    if t.sol_sekme != "profil" && t.sol_sekme != "arkadas" {
        t.sol_sekme = "sunucu".into();
    }
    if !["cokdusuk", "dusuk", "orta", "yuksek"].contains(&t.performans_seviye.as_str()) {
        t.performans_seviye = String::new();
    }
    if !t.istemci.zoom_kat.is_finite() {
        t.istemci.zoom_kat = 4.0;
    }
    t.istemci.zoom_kat = t.istemci.zoom_kat.clamp(1.5, 128.0);
    if !t.istemci.zoom_baslangic.is_finite() {
        t.istemci.zoom_baslangic = 3.0;
    }
    t.istemci.zoom_baslangic = t.istemci.zoom_baslangic.clamp(1.5, 16.0);
    // İkisi aynı anda açık olamaz
    if t.istemci.dusuk_sistem && t.istemci.guclu_sistem {
        t.istemci.guclu_sistem = false;
    }
    if t.istemci.konum != "sag-ust" {
        t.istemci.konum = "sol-ust".into();
    }
    t.pencere.w = t.pencere.w.clamp(1000, 4000);
    t.pencere.h = t.pencere.h.clamp(640, 3000);
    t
}

static MEVCUT: LazyLock<Mutex<Ayarlar>> = LazyLock::new(|| Mutex::new(Ayarlar::default()));

fn dosya() -> std::path::PathBuf {
    kullanici_klasoru().join("ayarlar.json")
}

/// Değerleri tek tek okuyup ayarlara yerleştirir (biri bozuksa diğerleri kaybolmasın)
fn birlestir(taban: &Ayarlar, yeni: &Value) -> Ayarlar {
    let mut tam = serde_json::to_value(taban).unwrap_or(Value::Null);
    if let (Some(hedef), Some(kaynak)) = (tam.as_object_mut(), yeni.as_object()) {
        for (k, v) in kaynak {
            if hedef.contains_key(k) {
                // Tek bir alan bozuksa onu atla
                let mut deneme = hedef.clone();
                deneme.insert(k.clone(), v.clone());
                if serde_json::from_value::<Ayarlar>(Value::Object(deneme)).is_ok() {
                    hedef.insert(k.clone(), v.clone());
                } else if k == "ram" {
                    // Arayüz RAM'i metin olarak gönderebilir ("6")
                    if let Some(n) = v.as_str().and_then(|x| x.parse::<u32>().ok()) {
                        hedef.insert(k.clone(), Value::from(n));
                    }
                }
            }
        }
    }
    serde_json::from_value(tam).unwrap_or_else(|_| taban.clone())
}

pub fn yukle() {
    let mut a = Ayarlar::default();
    if let Ok(metin) = std::fs::read_to_string(dosya()) {
        if let Ok(mut okunan) = serde_json::from_str::<Value>(&metin) {
            // Eski sürümden geçiş: "fabric: false" ise vanilla
            if okunan.get("yukleyici").is_none() && okunan.get("fabric") == Some(&Value::Bool(false)) {
                okunan["yukleyici"] = Value::from("vanilla");
            }
            a = birlestir(&a, &okunan);
        }
    }
    *MEVCUT.lock().unwrap() = duzelt(a);
}

impl Ayarlar {
    /// Hafif mod: Performans teması, Düşük / Çok düşük ayar ya da (ayar seçilmemişse) zayıf
    /// bilgisayar. Launcher'da animasyonlar, bulanık cam ve pencere saydamlığı kapanır.
    pub fn hafif_mi(&self) -> bool {
        self.tema == "performans"
            || self.tema == "sade"
            || ["cokdusuk", "dusuk"].contains(&self.performans_seviye.as_str())
            || (self.performans_seviye.is_empty() && self.sistem_zayif == Some(true))
    }

    /// Klip (geçmiş) kaydı için bilgisayarın seviyesi: "yuksek", "orta" ya da "dusuk" (Çok düşük dahil).
    /// Önce seçilen hazır ayar (Ayarlar > Performans), yoksa sistem taraması; ikisi de yoksa "orta".
    pub fn klip_seviye(&self) -> &'static str {
        let s = if !self.performans_seviye.is_empty() {
            self.performans_seviye.as_str()
        } else if !self.sistem_seviye.is_empty() {
            self.sistem_seviye.as_str()
        } else if self.sistem_zayif == Some(true) {
            "dusuk"
        } else {
            "orta"
        };
        match s {
            "yuksek" => "yuksek",
            "cokdusuk" | "dusuk" => "dusuk",
            _ => "orta",
        }
    }
}

pub fn getir() -> Ayarlar {
    MEVCUT.lock().unwrap().clone()
}

pub fn kaydet(yeni: &Value) -> Ayarlar {
    let mut kilit = MEVCUT.lock().unwrap();
    let a = duzelt(birlestir(&kilit, yeni));
    *kilit = a.clone();
    drop(kilit);
    if let Ok(metin) = serde_json::to_string_pretty(&a) {
        let _ = std::fs::write(dosya(), metin);
    }
    a
}

/// Otomatik RAM: bilgisayarın belleğine göre oyuna verilecek GB (8 GB'lıkta 3, 16 GB'lıkta 6)
pub fn otomatik_ram_gb() -> u32 {
    match crate::cekirdek::toplam_ram_gb() {
        0 => 4,
        t if t < 6 => 2,
        t if t < 10 => 3,
        t if t < 14 => 4,
        t if t < 20 => 6,
        t if t < 28 => 8,
        _ => 10,
    }
}

/// Oyun açılırken kullanılacak RAM: otomatik açıksa bilgisayara göre, değilse seçilen
pub fn etkin_ram(a: &Ayarlar) -> u32 {
    if a.istemci.otomatik_ram {
        otomatik_ram_gb()
    } else {
        a.ram
    }
}
