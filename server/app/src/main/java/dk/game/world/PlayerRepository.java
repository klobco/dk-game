package dk.game.world;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findByAccountIdAndWorldId(long accountId, long worldId);

    List<Player> findByAccountId(long accountId);

    /** Locks the player row; always taken after the caller's village lock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Player p where p.id = ?1")
    Optional<Player> findByIdForUpdate(long id);

    @Query("select p from Player p where p.worldId = ?1 and lower(p.name) = lower(?2)")
    Optional<Player> findByName(long worldId, String name);

    @Query("select count(p) > 0 from Player p where p.worldId = ?1 and lower(p.name) = lower(?2)")
    boolean nameTaken(long worldId, String name);
}
