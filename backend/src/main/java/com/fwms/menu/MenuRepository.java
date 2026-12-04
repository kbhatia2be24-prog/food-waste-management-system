package com.fwms.menu;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuRepository extends JpaRepository<Menu, Long> {

    Optional<Menu> findByMealId(Long mealId);

    List<Menu> findByMealIdIn(Collection<Long> mealIds);
}
