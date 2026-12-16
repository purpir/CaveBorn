package ru.purpir.bestiary;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.util.*;

/** One mailbox per UUID in the overworld, shared across dimensions and respawns. */
final class MailState extends PersistentState {
    record Visit(String version, long lastLogin, long logins) {
        static final Codec<Visit> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("version").forGetter(Visit::version),
            Codec.LONG.fieldOf("last_login").forGetter(Visit::lastLogin),
            Codec.LONG.fieldOf("logins").forGetter(Visit::logins)
        ).apply(i, Visit::new));
    }

    record Account(List<Visit> history, String highest, List<Mail> letters) {
        static final Codec<Account> CODEC = RecordCodecBuilder.create(i -> i.group(
            Visit.CODEC.listOf().fieldOf("versions").forGetter(Account::history),
            Codec.STRING.fieldOf("highest").forGetter(Account::highest),
            Mail.CODEC.listOf().fieldOf("letters").forGetter(Account::letters)
        ).apply(i, Account::new));

        Account login(String version) {
            var visits = new ArrayList<>(history);
            long count = 1;
            for (var visit : history) {
                if (visit.version.equals(version)) {
                    count += visit.logins;
                    visits.remove(visit);
                    break;
                }
            }
            visits.addFirst(new Visit(version, System.currentTimeMillis(), count));
            String peak = history.isEmpty() || compare(version, highest) >= 0 ? version : highest;
            return new Account(List.copyOf(visits), peak, letters);
        }

        boolean eligible(String id, String release) {
            return compare(highest, release) <= 0 && letters.stream().noneMatch(m -> m.id().equals(id));
        }

        // CaveBorn versions end in the Minecraft target, e.g. 1.10-1.21.10.
        private static int compare(String a, String b) {
            try {
                return Version.parse(a.replaceFirst("-[0-9]+(\\.[0-9]+)+$", ""))
                    .compareTo(Version.parse(b.replaceFirst("-[0-9]+(\\.[0-9]+)+$", "")));
            } catch (VersionParsingException invalid) {
                throw new IllegalArgumentException(invalid);
            }
        }
    }

    private static final Codec<MailState> CODEC = Codec.unboundedMap(Codec.STRING, Account.CODEC)
        .fieldOf("players").xmap(MailState::new, state -> state.players).codec();
    private static final PersistentStateType<MailState> TYPE = new PersistentStateType<>(
        "caveborn_mail", context -> new MailState(Map.of()), context -> CODEC, null);
    private final Map<String, Account> players;

    private MailState(Map<String, Account> players) {
        this.players = new HashMap<>(players);
    }

    static MailState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    Account account(UUID id) {
        return players.get(id.toString());
    }

    Account login(UUID id, String version) {
        var current = players.getOrDefault(id.toString(), new Account(List.of(), "", List.of())).login(version);
        players.put(id.toString(), current);
        markDirty();
        return current;
    }

    void update(UUID id, List<Mail> letters) {
        var old = account(id);
        players.put(id.toString(), new Account(old.history, old.highest, List.copyOf(letters)));
        markDirty();
    }
}
