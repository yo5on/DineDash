package com.dinedash.menu;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    /** Items students can order: available, at an active counter. */
    @Query("""
            select m from MenuItem m, FoodCounter c
            where m.counterId = c.id and m.available = true and c.active = true
            order by c.name, m.name
            """)
    List<MenuItem> findOrderable();
}
