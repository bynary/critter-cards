package edu.cwi.swdv110.lootbox.gui;

/**
 * Lets VS Code's Run button start the game on the classpath.
 * Running a class that extends Application directly gives
 * "JavaFX runtime components are missing". Maven (mvn javafx:run) uses
 * CritterCardsApp directly.
 */
public class Launcher {
    public static void main(String[] args) {
        CritterCardsApp.main(args);
    }
}
