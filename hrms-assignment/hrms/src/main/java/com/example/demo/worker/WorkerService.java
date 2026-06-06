package com.example.demo.worker;

import com.example.demo.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WorkerService {

    private final WorkerRepository workerRepository;

    public Worker getActiveWorkerOrThrow(Long id) {
        return workerRepository.findByIdAndActiveTrue(id)
            .orElseThrow(() -> new ResourceNotFoundException("Worker not found or inactive: " + id));
    }

    public List<Worker> getAllWorkers() {
        return workerRepository.findAll();
    }

    @Transactional
    @CacheEvict(value = "activeWorkerCache", key = "#workerId")
    public Worker updateWorker(Long workerId, Worker update) {
        Worker existing = getActiveWorkerOrThrow(workerId);
        existing.setName(update.getName());
        existing.setDesignation(update.getDesignation());
        existing.setDailyWageRate(update.getDailyWageRate());
        return workerRepository.save(existing);
    }
}
