package dk.game.world;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findByAccountIdAndWorldId(long accountId, long worldId);

    List<Player> findByAccountId(long accountId);

    @Query("select count(p) > 0 from Player p where p.worldId = ?1 and lower(p.name) = lower(?2)")
    boolean nameTaken(long worldId, String name);
}
