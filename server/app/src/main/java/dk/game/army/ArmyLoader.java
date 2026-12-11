package dk.game.army;

import dk.game.message.MessageService;
import dk.game.report.ReportRepository;
import dk.game.rules.UnitType;
import dk.game.tribe.TribeService;
import dk.game.village.Village;
import dk.game.village.VillageRepository;
import dk.game.world.Player;
import dk.game.world.PlayerRepository;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Reads a village's troops on the way and in other villages, with the names of the villages involved. */
@Component
public class ArmyLoader {

    private final MovementRepository movements;
    private final StationRepository stations;
    private final VillageRepository villages;
    private final PlayerRepository players;
    private final ReportRepository reports;
    private final MessageService messages;
    private final TribeService tribes;

    public ArmyLoader(MovementRepository movements, StationRepository stations, VillageRepository villages,
                      PlayerRepository players, ReportRepository reports, MessageService messages,
                       TribeService tribes) {
        this.movements = movements;
        this.stations = stations;
        this.villages = villages;
        this.players = players;
        this.reports = reports;
        this.messages = messages;
        this.tribes = tribes;
    }

    public ArmyState load(Village village) {
        long id = village.getId();
        List<Movement> own = movements.findByHomeVillageIdOrderByArrivesAtAscIdAsc(id);
        List<Movement> incoming = movements.findByToVillageIdAndHomeVillageIdNotOrderByArrivesAtAscIdAsc(id, id);
        List<Station> hosted = stations.findByHostVillageIdOrderByIdAsc(id);
        List<Station> away = stations.findByHomeVillageIdOrderByIdAsc(id);

        Map<UnitType, Long> awayUnits = new EnumMap<>(UnitType.class);
        own.forEach(m -> m.getUnits().forEach((t, c) -> awayUnits.merge(t, c, Long::sum)));
        away.forEach(st -> st.getUnits().forEach((t, c) -> awayUnits.merge(t, c, Long::sum)));

        Set<Long> ids = new HashSet<>();
        for (Movement m : own) {
            ids.add(m.getFromVillageId());
            ids.add(m.getToVillageId());
        }
        for (Movement m : incoming) {
            ids.add(m.getFromVillageId());
            ids.add(m.getToVillageId());
        }
        hosted.forEach(st -> ids.add(st.getHomeVillageId()));
        away.forEach(st -> ids.add(st.getHostVillageId()));
        ids.add(id);

        long unread = 0;
        long unreadMessages = 0;
        long tribeNotices = 0;
        Instant protectedUntil = null;
        if (village.getPlayerId() != null) {
            unread = reports.countByPlayerIdAndReadFalse(village.getPlayerId());
            unreadMessages = messages.unreadCount(village.getPlayerId());
            tribeNotices = tribes.notices(village.getPlayerId());
            protectedUntil = players.findById(village.getPlayerId()).map(Player::getProtectedUntil).orElse(null);
        }
        return new ArmyState(own, incoming, hosted, away, refs(ids), awayUnits, unread, unreadMessages, tribeNotices,
                protectedUntil);
    }

    public Map<Long, VillageRef> refs(Set<Long> villageIds) {
        List<Village> found = villages.findAllById(villageIds);
        Set<Long> playerIds = found.stream().map(Village::getPlayerId).filter(p -> p != null).collect(Collectors.toSet());
        Map<Long, Player> owners = players.findAllById(playerIds).stream()
                .collect(Collectors.toMap(Player::getId, Function.identity()));
        Map<Long, VillageRef> refs = new HashMap<>();
        for (Village v : found) {
            Player owner = v.getPlayerId() == null ? null : owners.get(v.getPlayerId());
            refs.put(v.getId(), new VillageRef(v.getId(), v.getName(), v.getX(), v.getY(),
                    owner == null ? null : owner.getName(), owner == null ? null : owner.getId()));
        }
        return refs;
    }

    public VillageRef ref(long villageId) {
        return refs(Set.of(villageId)).get(villageId);
    }
}
