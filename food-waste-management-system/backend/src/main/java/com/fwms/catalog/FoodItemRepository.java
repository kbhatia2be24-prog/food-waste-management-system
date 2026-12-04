package com.fwms.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodItemRepository extends JpaRepository<FoodItem, Long> {

    List<FoodItem> findByActiveTrueOrderByNameAsc();
}
