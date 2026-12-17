package net.gitsaibot.af;

import android.app.Application;

import net.gitsaibot.af.kit.Apparence;

/** Démarrage de l'app : applique le thème choisi (Système · Clair · Sombre). */
public class AfApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Apparence.appliquerTheme(this);
    }
}
