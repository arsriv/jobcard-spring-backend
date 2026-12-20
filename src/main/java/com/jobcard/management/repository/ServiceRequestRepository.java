package com.jobcard.management.repository;

import com.jobcard.management.enums.JobStatus;
import com.jobcard.management.model.ServiceRequest;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ServiceRequestRepository extends MongoRepository<ServiceRequest, String> {
    List<ServiceRequest> findByEmpIdOrderBySubmissionDateDesc(String empId);
    List<ServiceRequest> findByAssignedToOrderBySubmissionDateDesc(String officerName);
    List<ServiceRequest> findAllByOrderBySubmissionDateDesc();
    long countByStatus(JobStatus status);
    boolean existsByEmpId(String empId);
    long countByEmpId(String empId);
    long countByEmpIdAndStatus(String empId, JobStatus status);
    long countByAssignedTo(String officerName);
    long countByAssignedToAndStatus(String officerName, JobStatus status);
    
    record Workload(String owner, long total, long active, long completed) {}

    String COUNTS = ", total: { $sum: 1 }, active: { $sum: { $cond: [{ $in: ['$status', ['PENDING','PROCESSING']] },1,0] } }, completed: { $sum: { $cond: [{ $eq: ['$status','COMPLETED'] },1,0] } } } }";
    String PROJECT = "{ $project: { _id: 0, owner: '$_id', total: 1, active: 1, completed: 1 } }";

    @Aggregation(pipeline = {"{ $group: { _id: '$empId'" + COUNTS, PROJECT})
    List<Workload> workloadsByUser();

    @Aggregation(pipeline = {"{ $group: { _id: '$assignedTo'" + COUNTS, PROJECT})
    List<Workload> workloadsByOfficer();

    @Aggregation(pipeline = {
        "{ $group: { _id: '$empId' } }",
        "{ $count: 'count' }"
    })
    long countDistinctEmpId();
}
