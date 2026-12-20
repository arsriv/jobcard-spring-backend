package com.jobcard.management.controller;

import com.jobcard.management.dto.request.JobSubmitRequest;
import com.jobcard.management.dto.response.ApiResponse;
import com.jobcard.management.dto.response.JobResponse;
import com.jobcard.management.security.UserPrincipal;
import com.jobcard.management.service.DemoService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/demo")
public class DemoController {
    private final DemoService demo;

    public DemoController(DemoService demo) { this.demo = demo; }

    @GetMapping("/jobs")
    public ApiResponse<List<JobResponse>> list(@AuthenticationPrincipal UserPrincipal visitor) {
        return ApiResponse.success("Demo requests", demo.list(visitor.getId()));
    }

    @GetMapping("/jobs/{jobId}")
    public ApiResponse<JobResponse> get(@AuthenticationPrincipal UserPrincipal visitor, @PathVariable String jobId) {
        return ApiResponse.success("Demo request", demo.get(visitor.getId(), jobId));
    }

    @PostMapping("/jobs")
    public ApiResponse<JobResponse> submit(@AuthenticationPrincipal UserPrincipal visitor,
                                           @Valid @RequestBody JobSubmitRequest request) {
        return ApiResponse.success("Demo request created", demo.submit(visitor.getId(), request));
    }

    @DeleteMapping("/session")
    public void end(@AuthenticationPrincipal UserPrincipal visitor) {
        demo.end(visitor.getId());
    }
}
