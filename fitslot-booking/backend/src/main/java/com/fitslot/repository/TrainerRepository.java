package com.fitslot.repository;

import com.fitslot.model.Trainer;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainerRepository extends JpaRepository<Trainer, Long> {
  List<Trainer> findAllByOrderByIdAsc();
}
