package com.toprakeker.unstableweapons.common.menu;

import com.toprakeker.unstableweapons.common.rod.ArmedRod;
import com.toprakeker.unstableweapons.common.settings.Settings;
import com.toprakeker.unstableweapons.common.weapon.MagazineEntry;
import java.util.List;
import java.util.Map;

/**
 * What the menu needs from the platform, for ONE viewing player. Fabric and Paper implement it on top of the code the
 * commands use (GiveService, the config file, the rod book, magazines, the immortal list), so a menu click and the
 * matching command do exactly the same thing.
 */
public interface MenuHost {

    record PlayerRef(String uuid, String name) {
    }

    record Result(boolean ok, String message) {
        public static Result ok(String message) {
            return new Result(true, message);
        }

        public static Result fail(String message) {
            return new Result(false, message);
        }
    }

    /** Where a stasis rod / totem teleports to: the bobber / pop spot, where the player stands, or the looked-at block. */
    enum Spot { NONE, HERE, LOOK }

    /**
     * One "Give" click: {@code overrides} = per-item settings as "key=value ..." text (validated by the give code),
     * victims for thorns / null totem, spot for stasis rods / totems.
     */
    record GiveOrder(String weapon, String variant, int amount, boolean infinite, String overrides,
                     List<PlayerRef> victims, Spot spot) {
    }

    /** Op (or console-level) rights: server options. */
    boolean isAdmin();

    /** May use /orbital (op, trusted, timed grant): get weapons, weapon settings, magazine. */
    boolean canUse();

    String uuid();

    String name();

    /** Registered weapon ids. */
    List<String> weaponIds();

    /** Default item name of a weapon ("Nuke Shot"), or null. */
    String weaponName(String id);

    /** Live settings of a weapon system (the same object the commands change), null when unknown. */
    Settings system(String id);

    /** Live global settings (/oconfig). */
    Settings global();

    /** Persist a change made to {@code scope} ("global" or a system id): save the config file, apply globals, log. */
    void saved(String scope, String path);

    List<PlayerRef> onlinePlayers();

    Result give(GiveOrder order);

    /** The "Weapon Menu" item (opens this menu on right click). */
    Result giveMenuItem();

    /** The viewer's armed Unstable rods. */
    List<ArmedRod> rods();

    Result fireRod(String id);

    Result disarmRod(String id);

    Result clearRods();

    List<MagazineEntry> magazine();

    Result fireMagazine(boolean all);

    Result clearMagazine();

    /** Immortal players: uuid -> name. */
    Map<String, String> immortals();

    Result setImmortal(PlayerRef player, boolean on);

    /** A chat line (green ok, red error). */
    void message(Result r);

    /** A chat line that puts {@code command} into the chat box when clicked. */
    void suggest(String text, String command);

    /** Prints /orbital help page 1 in chat. */
    void showHelp();

    /** Closes the menu. */
    void close();
}
