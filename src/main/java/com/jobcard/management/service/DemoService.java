package com.jobcard.management.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobcard.management.dto.request.JobSubmitRequest;
import com.jobcard.management.dto.response.JobResponse;
import com.jobcard.management.dto.response.JwtAuthResponse;
import com.jobcard.management.enums.JobStatus;
import com.jobcard.management.enums.Role;
import com.jobcard.management.exception.BadRequestException;
import com.jobcard.management.exception.ResourceNotFoundException;
import com.jobcard.management.exception.UnauthorizedException;
import com.jobcard.management.security.JwtTokenProvider;
import com.jobcard.management.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.*;

/** Disposable workspaces only. No production repository or refresh permission. */
@Service
public class DemoService {
    public static final String EMAIL = "visitor@deskrelay.invalid";
    private static final long MINUTE = 60_000L;
    private final JwtTokenProvider tokens;
    private final ObjectMapper mapper;
    private final boolean enabled;
    private final Map<String, Workspace> sessions = new HashMap<>();
    private final Map<String, Window> attempts = new HashMap<>();

    private static class Window {
        private long start;
        private int count;

        boolean allowed(long now, int limit) {
            if (now - start >= MINUTE) {
                start = now;
                count = 0;
            }
            return ++count <= limit;
        }
    }

    private static class Workspace {
        final long expires = System.currentTimeMillis() + 15 * MINUTE;
        final List<JobResponse> jobs = new ArrayList<>();
        final Window actions = new Window();
    }

    public DemoService(JwtTokenProvider tokens, ObjectMapper mapper,
                       @Value("${DEMO_ENABLED:true}") boolean enabled) {
        this.tokens = tokens;
        this.mapper = mapper;
        this.enabled = enabled;
    }

    public static boolean isDemo(String email) {
        return email != null && EMAIL.equalsIgnoreCase(email.trim());
    }

    public static void requireRegular(String email) {
        if (isDemo(email)) throw new BadRequestException("This address is reserved for the demo.");
    }

    private static ResponseStatusException limited() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Demo limit reached. Please try again later.");
    }

    public synchronized JwtAuthResponse start(String password, String remoteAddress) {
        if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Demo is disabled.");
        long now = System.currentTimeMillis();
        if (sessions.size() >= 250 || attempts.size() >= 1000 ||
                !attempts.computeIfAbsent(remoteAddress, k -> new Window()).allowed(now, 15)) throw limited();
        // This is a public demo passphrase, never a credential for a database account.
        if (!"Explore-DeskRelay".equals(password)) throw new UnauthorizedException("Invalid email or password");
        String id = UUID.randomUUID().toString();
        UserPrincipal visitor = UserPrincipal.builder().id(id).name("Alex Morgan").email(EMAIL).role(Role.USER).build();
        Workspace space = new Workspace();
        seed(space, "Laptop", "VPN Setup", JobStatus.PROCESSING, "Checking the VPN profile.");
        seed(space, "Printer", "Printer Setup", JobStatus.PENDING, "");
        seed(space, "Desktop", "Software Installation", JobStatus.COMPLETED, "Installed and tested the requested software.");
        seed(space, "Laptop", "Hardware Repair", JobStatus.COMPLETED, "Replaced the keyboard.");
        seed(space, "Scanner", "Driver Installation", JobStatus.REJECTED, "Duplicate request. The driver is already installed.");
        sessions.put(id, space);
        return new JwtAuthResponse(tokens.accessToken(visitor, true), null, "Bearer", id,
                visitor.getName(), EMAIL, Role.USER);
    }

    private static void seed(Workspace space, String machine, String service, JobStatus status, String notes) {
        JobSubmitRequest request = new JobSubmitRequest();
        request.setMachineType(machine);
        request.setServices(List.of(service));
        request.setDivision("Design");
        JobResponse job = create(request, 1042 - space.jobs.size());
        job.setStatus(status);
        if (status != JobStatus.PENDING) job.setAssignedTo("Sam Lee");
        job.setNotes(notes);
        job.setSubmissionDate(LocalDateTime.now().minusDays(space.jobs.size()).minusHours(2));
        job.setLastUpdated(job.getSubmissionDate().plusHours(1));
        space.jobs.add(job);
    }

    private static JobResponse create(JobSubmitRequest request, int number) {
        request.setUserName("Alex Morgan");
        request.setEmail(EMAIL);
        request.setEmpId("DEMO");
        return JobResponse.fromServiceRequest(JobRequestService.buildJob(request, "REQ-" + number));
    }

    private Workspace workspace(String id) {
        Workspace space = sessions.get(id);
        long now = System.currentTimeMillis();
        if (space == null || space.expires <= now) {
            sessions.remove(id);
            throw new UnauthorizedException("Demo expired. Start a new demo.");
        }
        if (!space.actions.allowed(now, 60)) throw limited();
        return space;
    }

    public synchronized List<JobResponse> list(String id) {
        return List.copyOf(workspace(id).jobs);
    }

    public synchronized JobResponse get(String id, String jobId) {
        return workspace(id).jobs.stream().filter(j -> j.getId().equals(jobId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Job", "id", jobId));
    }

    public synchronized JobResponse submit(String id, JobSubmitRequest request) {
        Workspace space = workspace(id);
        if (space.jobs.size() >= 15) throw limited();
        try {
            if (mapper.writeValueAsBytes(request).length > 8192) throw new BadRequestException("Demo requests are limited to 8 KB.");
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Invalid demo request");
        }
        JobResponse job = create(request, 1038 + space.jobs.size());
        space.jobs.add(0, job);
        return job;
    }

    @Scheduled(fixedDelay = MINUTE)
    public synchronized void purge() {
        long now = System.currentTimeMillis();
        sessions.values().removeIf(s -> s.expires <= now);
        attempts.values().removeIf(w -> now - w.start >= MINUTE);
    }

    public synchronized void end(String id) {
        sessions.remove(id);
    }
}
