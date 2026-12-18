package net.gitsaibot.af;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * L'icône de l'app (maquette docs/maquettes/af-12-icone.png) : une icône adaptative avec un fond,
 * un dessin et un calque monochrome pour les icônes à thème, comme le demande le guide de style du
 * kit. Le dessin doit rester le même partout : fichier Arcticons, icône de l'app, icône des écrans.
 */
@RunWith(RobolectricTestRunner.class)
public class AfIconeTest {

	/** Les tests tournent depuis le dossier « app » ou depuis la racine du dépôt, selon l'outil. */
	private static Path racine() {
		Path ici = Paths.get("").toAbsolutePath();
		return Files.exists(ici.resolve("branding")) ? ici : ici.getParent();
	}

	private static String lire(String chemin) throws Exception {
		return new String(Files.readAllBytes(racine().resolve(chemin)), StandardCharsets.UTF_8);
	}

	/** Tous les tracés d'un fichier, mis bout à bout, sans tenir compte des espaces. */
	private static String traces(String fichier, String attribut) {
		Matcher m = Pattern.compile(attribut + "=\"([^\"]+)\"").matcher(fichier);
		StringBuilder tout = new StringBuilder();
		while (m.find()) tout.append(m.group(1));
		return tout.toString().replaceAll("\\s+", "");
	}

	@Test
	public void lIconeEstAdaptativeAvecUnCalqueMonochrome() {
		Context context = ApplicationProvider.getApplicationContext();
		for (int icone : new int[] { R.mipmap.ic_launcher, R.mipmap.ic_launcher_round }) {
			Drawable dessin = context.getDrawable(icone);
			assertTrue("L'icône de l'app devrait être une icône adaptative", dessin instanceof AdaptiveIconDrawable);
			AdaptiveIconDrawable adaptative = (AdaptiveIconDrawable) dessin;
			assertNotNull(adaptative.getBackground());
			assertNotNull(adaptative.getForeground());
			assertNotNull("Il manque le calque monochrome, pour les icônes à thème", adaptative.getMonochrome());
		}
	}

	@Test
	public void leDessinEstLeMemePartout() throws Exception {
		String arcticons = traces(lire("branding/arcticons/gust_busters.svg"), " d");
		assertTrue("Le fichier Arcticons n'a pas de tracé", arcticons.length() > 0);
		assertEquals("L'icône de l'app ne suit plus le dessin Arcticons", arcticons,
				traces(lire("app/src/main/res/drawable/ic_launcher_foreground.xml"), "android:pathData"));
		assertEquals("L'icône des écrans ne suit plus le dessin Arcticons", arcticons,
				traces(lire("app/src/main/res/drawable/ic_trait.xml"), "android:pathData"));
	}
}
