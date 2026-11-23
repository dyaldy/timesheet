package com.example.timesheet.api.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.timesheet.api.dto.request.UserCreateRequest;
import com.example.timesheet.api.dto.request.UserPatchRequest;
import com.example.timesheet.api.dto.response.UserResponse;
import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.service.UserService;

import jakarta.validation.Valid;

/**
 * User management (FR-USER-01/02). Admin only.
 *
 * <p>Nothing here decides who may do what — that is {@link UserService}'s job, and
 * the filter chain already restricts {@code /api/users/**} to ADMIN. This class
 * only maps between DTOs and the service and picks the HTTP status: 200 for a
 * read or an update, 201 for a new account. Entities never cross this boundary;
 * {@link UserResponse} has no password field.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	/** All accounts, for the admin user screen. 200. */
	@GetMapping
	List<UserResponse> list() {
		return this.userService.list().stream().map(UserResponse::of).toList();
	}

	/** Creates an account. 201, or 409 when the email is already in use. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	UserResponse create(@Valid @RequestBody UserCreateRequest request) {
		UserEntity created = this.userService.create(request.name(), request.email(), request.password(),
				request.role());
		return UserResponse.of(created);
	}

	/** Changes name, role and/or status. 200, 404 for an unknown id, 403 for a blocked change. */
	@PatchMapping("/{id}")
	UserResponse patch(@PathVariable Long id, @Valid @RequestBody UserPatchRequest request) {
		UserEntity updated = this.userService.patch(id, request.name(), request.role(), request.status());
		return UserResponse.of(updated);
	}

}
