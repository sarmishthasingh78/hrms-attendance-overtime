package com.example.demo.worker;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("api/workers")
@RequiredArgsConstructor
public class WorkerController {

    private final WorkerService workerService;

    @GetMapping
    public List<Worker> getAll() {
        return workerService.getAllWorkers();
    }

    @PutMapping("{id}")
    public Worker update(@PathVariable Long id, @Valid @RequestBody Worker worker) {
        return workerService.updateWorker(id, worker);
    }
}
