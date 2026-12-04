package com.fwms.inventory;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @Query("""
            select i from Inventory i
            join fetch i.ingredient
            where i.mess.id = :messId
            order by i.ingredient.name asc
            """)
    List<Inventory> findForMess(@Param("messId") Long messId);

    Optional<Inventory> findByMessIdAndIngredientId(Long messId, Long ingredientId);

    Optional<Inventory> findByIdAndMessId(Long id, Long messId);
}
