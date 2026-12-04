package com.fwms.mess;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessRepository extends JpaRepository<Mess, Long> {

    List<Mess> findByActiveTrueOrderByNameAsc();
}
