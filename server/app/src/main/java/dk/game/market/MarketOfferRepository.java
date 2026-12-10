package dk.game.market;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MarketOfferRepository extends JpaRepository<MarketOffer, Long> {

    List<MarketOffer> findByVillageIdOrderByIdAsc(long villageId);

    /** Other villages' offers in a world, newest first. */
    List<MarketOffer> findByWorldIdAndVillageIdNotOrderByIdDesc(long worldId, long villageId, Pageable page);

    /** Locks the offer row; always taken after the caller's own village lock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from MarketOffer o where o.id = ?1")
    Optional<MarketOffer> findByIdForUpdate(long id);
}
