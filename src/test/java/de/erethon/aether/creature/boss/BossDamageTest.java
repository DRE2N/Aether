package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BroodSettings;
import de.erethon.aether.combat.CryptSettings;
import de.erethon.aether.combat.GildedSettings;
import de.erethon.aether.combat.LeshySettings;
import de.erethon.aether.combat.MobSettings;
import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.combat.TwinsSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Every attack needs a value for its damage, or the fight would end with an error when it lands. */
class BossDamageTest {

    private static final Path SOURCES = Path.of("src/main/java/de/erethon/aether/creature/boss");
    private static final Pattern USED = Pattern.compile("\\b(?:hurt|nip|enchant|strike|blow|pound)\\(([^;]*)");
    private static final Pattern NAME = Pattern.compile("\"(\\w+)\"");

    private record Boss(MobSettings settings, List<BossForm> forms, List<String> files) {
    }

    private static final Map<String, Boss> BOSSES = Map.of(
            "Zamuel", new Boss(CryptSettings.ZAMUEL, List.of(ZamuelMoves.ZAMUEL), List.of("ZamuelBoss")),
            "Algatus", new Boss(CryptSettings.ALGATUS, List.of(AlgatusMoves.ALGATUS, AlgatusMoves.SKARUL), List.of("AlgatusBoss")),
            "Broodmother", new Boss(BroodSettings.SETTINGS, List.of(BroodMoves.BROODING, BroodMoves.SPENT), List.of("BroodmotherBoss")),
            "Gilded", new Boss(GildedSettings.SETTINGS, List.of(GildedMoves.STATUE, GildedMoves.RIFT, GildedMoves.SUN), List.of("GildedBoss", "GildedHands")),
            "Twins", new Boss(TwinsSettings.SETTINGS, List.of(TwinsMoves.OREN, TwinsMoves.IVA), List.of("TwinsBoss")),
            "Strix", new Boss(StrixSettings.SETTINGS, List.of(StrixMoves.OWL), List.of("StrixFinale", "StrixBeam", "StrixDive")),
            "Bailiff", new Boss(StrixSettings.BAILIFF_ATTACKS, List.of(StrixPorcelainMoves.BAILIFF), List.of("StrixPorcelainGuardian")),
            "Figurine", new Boss(StrixSettings.FIGURINE_ATTACKS, List.of(StrixPorcelainMoves.FIGURINE), List.of("StrixPorcelainGuardian", "StrixFigurine")),
            "Gladiators", new Boss(StrixSettings.MURMILLO_ATTACKS, List.of(StrixPorcelainMoves.MURMILLO), List.of()),
            "Leshy", new Boss(LeshySettings.SETTINGS, List.of(LeshyMoves.form()), List.of("LeshyBoss")));

    @Test
    void everyAttackHasADamageAndEveryDamageAnAttack() throws IOException {
        for (Map.Entry<String, Boss> entry : BOSSES.entrySet()) check(entry.getKey(), entry.getValue());
        check("Retiarius", new Boss(StrixSettings.RETIARIUS_ATTACKS, List.of(StrixPorcelainMoves.RETIARIUS), List.of()));
    }

    private static void check(String name, Boss boss) throws IOException {
        Set<String> attacks = boss.forms().stream().flatMap(form -> form.moves().stream())
                .filter(move -> move.strikes().stream().anyMatch(strike -> strike.part() > 0)).map(BossMove::animation).collect(Collectors.toCollection(HashSet::new));
        for (String file : boss.files()) {
            Matcher used = USED.matcher(Files.readString(SOURCES.resolve(file + ".java")).replace("()", ""));
            while (used.find()) {
                Matcher attack = NAME.matcher(used.group(1));
                while (attack.find()) attacks.add(attack.group(1));
            }
        }
        Set<String> set = boss.settings().groups().stream().flatMap(group -> group.fields().stream()).map(MobSettings.Field::path)
                .filter(path -> path.startsWith(MobSettings.DAMAGE)).map(path -> path.substring(MobSettings.DAMAGE.length())).collect(Collectors.toSet());
        assertEquals(set, attacks, name);
    }

    @Test
    void everyBossCanBeMultipliedAsAWhole() {
        List<String> ofStrix = List.of("Bailiff", "Figurine", "Gladiators");
        YamlConfiguration mob = new YamlConfiguration();
        mob.set(MobSettings.MULTIPLIER, 150);
        for (Map.Entry<String, Boss> entry : BOSSES.entrySet()) {
            MobSettings settings = entry.getValue().settings();
            assertEquals(1, settings.multiplier(null), entry.getKey());
            assertEquals(ofStrix.contains(entry.getKey()) ? 1 : 1.5, settings.multiplier(mob), entry.getKey());
        }
    }

    @Test
    void theStrongestBlowOfAMoveTakesAllOfIt() {
        for (Boss boss : BOSSES.values()) for (BossForm form : boss.forms()) for (BossMove move : form.moves()) {
            double most = move.strikes().stream().mapToDouble(Strike::part).max().orElse(1);
            assertTrue(most == 1 || move.animation().equals("scream"), form.model() + " " + move.animation());
        }
    }
}
