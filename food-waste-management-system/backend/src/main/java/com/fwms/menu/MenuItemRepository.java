package com.fwms.menu;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    @Query("""
            select mi from MenuItem mi
            join fetch mi.foodItem
            where mi.menu.id = :menuId
            """)
    List<MenuItem> findForMenu(@Param("menuId") Long menuId);

    @Query("""
            select mi from MenuItem mi
            join fetch mi.foodItem
            where mi.menu.id in :menuIds
            """)
    List<MenuItem> findForMenus(@Param("menuIds") Collection<Long> menuIds);

    void deleteByMenuId(Long menuId);
}
