package com.fwms.operations;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodConsumptionRepository extends JpaRepository<FoodConsumption, Long> {

    Optional<FoodConsumption> findByMealId(Long mealId);

    List<FoodConsumption> findByMealIdIn(Collection<Long> mealIds);
}
