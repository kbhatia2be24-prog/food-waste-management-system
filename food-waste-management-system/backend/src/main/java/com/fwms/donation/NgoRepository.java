package com.fwms.donation;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NgoRepository extends JpaRepository<Ngo, Long> {

    List<Ngo> findByActiveTrueOrderByNameAsc();
}
