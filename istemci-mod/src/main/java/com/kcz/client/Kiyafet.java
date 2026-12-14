package com.kcz.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.kcz.client.surum.Uyum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Launcher'daki dolaptan giyilen şapka, maske, zırh, sırt ve pelerin, oyuncunun üstünde. Sadece görüntüdür: korumaz,
 * sunucuya gitmez. Gerçek zırh her zaman görünür (savaşta kimse yanılmasın): aynı yerdeki süs zırh çizilmez.
 */
public final class Kiyafet {
	private Kiyafet() {
	}

	public record Parca(PetModel model, Matrix4f[] kemik) {
	}

	/** Sürüm katmanının verdiği kemikler (kafa, gövde, sağ kol, sol kol, sağ bacak, sol bacak); birim 1 blok, y aşağı */
	private static final float PIKSEL = 1f / 16f;

	/** Bu oyuncunun giydikleri görünür mü; görünürse dolabı */
	private static Dolap dolap(AbstractClientPlayer o, double uzakKare) {
		Minecraft mc = Minecraft.getInstance();
		String ayar = Ayar.get().kiyafetler;
		if (o == null || "kapali".equals(ayar) || o.isInvisible() || o.isSpectator()) return null;
		if (o == mc.player) return KczOyunculari.benimDolap();
		double enUzak = Performans.uzakVarlik ? 14 : 36;
		if (!"herkes".equals(ayar) || uzakKare > enUzak * enUzak) return null;
		KczOyunculari.Kisi k = KczOyunculari.kisi(Uyum.profilAdi(o.getGameProfile()));
		return k == null ? null : k.dolap();
	}

	private static boolean zirhli(AbstractClientPlayer o, EquipmentSlot yer) {
		ItemStack e = o.getItemBySlot(yer);
		return !e.isEmpty() && e.getItem() != Items.ELYTRA;
	}

	/** Omuzdaki petin oturacağı yükseklik: giyilen süs zırhın omuzluğu */
	static float omuzUstu(AbstractClientPlayer o) {
		Dolap d = dolap(o, 0);
		PetModel z = d == null || zirhli(o, EquipmentSlot.CHEST) ? null : PetModel.kiyafet(d.zirh());
		return z == null ? 24.2f : z.omuzUstu;
	}

	/**
	 * @param kemik oyuncu modelinin kemikleri (bu dizi değişir)
	 * @param savrulma pelerin: arkaya açılma, yana yatma (derece)
	 * @param pelerinli oyuncunun kendi Minecraft pelerini de var mı
	 */
	public static List<Parca> hazirla(AbstractClientPlayer o, double uzakKare, Matrix4f[] kemik, float arkaya, float yana, boolean pelerinli, float kt) {
		Dolap d = dolap(o, uzakKare);
		if (d == null) return List.of();
		List<Parca> l = new ArrayList<>(5);
		double sn = (o.tickCount + kt) / 20.0 + o.getId() % 7;
		// Oyunda y aşağı ve yüz -z'ye bakar; çizimlerde y yukarı, yüz +z
		Matrix4f[] k = new Matrix4f[7];
		for (int i = 0; i < 6; i++) k[i] = new Matrix4f(kemik[i]).scale(PIKSEL, -PIKSEL, -PIKSEL);
		boolean gogus = zirhli(o, EquipmentSlot.CHEST), elitra = o.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA;
		PetModel zirh = PetModel.kiyafet(d.zirh());
		k[6] = new Matrix4f(k[1]).translate(0, 0, gogus || zirh != null ? -3.2f : -2.3f);

		ItemStack bas = o.getItemBySlot(EquipmentSlot.HEAD);
		if (!(bas.getItem() instanceof BlockItem)) { // kafada balkabağı, kuru kafa, sancak varsa şapka takılmaz
			Matrix4f[] kb = k;
			if (!bas.isEmpty()) {
				kb = k.clone(); // gerçek miğferin üstüne oturur
				kb[0] = new Matrix4f(k[0]).translate(0, 4, 0).scale(1.15f).translate(0, -4, 0);
			}
			PetModel sapka = tur(d.sapka(), "sapka"), maske = tur(d.maske(), "maske");
			if (sapka != null) {
				Matrix4f[] ks = kb.clone();
				ks[0] = new Matrix4f(kb[0]).translate(0.013f, 0.021f, 0.017f);
				l.add(new Parca(sapka, sapka.giyili(ks, sn)));
				if (maske != null && !sapka.kes.isEmpty()) {
					PetModel kesik = PetModel.kiyafet(maske.id + "@" + sapka.kes);
					if (kesik != null) maske = kesik;
				}
			}
			if (maske != null) l.add(new Parca(maske, maske.giyili(kb, sn)));
		}
		if (zirh != null && "zirh".equals(zirh.tur)) {
			Matrix4f[] kz = k.clone();
			if (gogus) kz[1] = kz[2] = kz[3] = null;
			if (zirhli(o, EquipmentSlot.LEGS)) kz[4] = kz[5] = null;
			if (kz[1] != null || kz[4] != null) l.add(new Parca(zirh, zirh.giyili(kz, sn)));
		}
		if (!elitra && !o.isFallFlying()) {
			PetModel sirt = tur(d.sirt(), "sirt"), pelerin = tur(d.pelerin(), "pelerin");
			if (sirt != null) l.add(new Parca(sirt, sirt.giyili(k, sn)));
			if (pelerin != null) {
				Matrix4f[] kp = k.clone();
				double a = arkaya + 2 + Math.sin(sn * 1.7) * 2;
				kp[6] = new Matrix4f(k[6]).translate(0, 0, pelerinli ? -1.3f : 0).rotateX((float) Math.toRadians(a)).rotateZ((float) Math.toRadians(-yana)).rotateY((float) Math.toRadians(yana));
				l.add(new Parca(pelerin, pelerin.giyili(kp, sn)));
			}
		}
		return l;
	}

	private static PetModel tur(String id, String tur) {
		PetModel m = PetModel.kiyafet(id);
		return m != null && tur.equals(m.tur) ? m : null;
	}
}
