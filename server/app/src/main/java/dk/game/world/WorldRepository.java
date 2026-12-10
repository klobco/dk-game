package dk.game.world;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WorldRepository extends JpaRepository<World, Long> {

    boolean existsByNameIgnoreCase(String name);
}
