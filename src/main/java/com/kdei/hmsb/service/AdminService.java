package com.kdei.hmsb.service;

import com.kdei.hmsb.dto.DepartmentRequest;
import com.kdei.hmsb.dto.DoctorRequest;
import com.kdei.hmsb.dto.ScheduleRequest;
import com.kdei.hmsb.model.Department;
import com.kdei.hmsb.model.Doctor;
import com.kdei.hmsb.model.Schedule;

import java.util.List;

public interface AdminService {
    Doctor addDoctor(DoctorRequest req);
    Doctor updateDoctor(Long id, DoctorRequest req);
    void deleteDoctor(Long id);
    Department addDepartment(DepartmentRequest req);
    List<Department> getAllDepartments();
    List<Department> getAllDepartments(int page, int size);
    Schedule createSchedule(ScheduleRequest req);
    void assignRoleToUser(Long userId, String roleName);
    String resetUserPassword(Long userId, String newPlainPassword);
}
