package com.freepos.v1.user;

import com.freepos.v1.common.ResourceNotFoundException;
import com.freepos.v1.model.Users;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;

    @GetMapping
    public List<UserResponse> list() {
        return userRepository.findAll(Sort.by("name")).stream().map(UserResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody UserRequest request) {
        Users user = new Users();
        user.setName(request.name().trim());
        user.setRole(request.role());
        return UserResponse.from(userRepository.save(user));
    }

    @PutMapping("/{id}")
    @Transactional
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UserRequest request) {
        Users user = findOrThrow(id);
        user.setName(request.name().trim());
        user.setRole(request.role());
        return UserResponse.from(user);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long id) {
        userRepository.delete(findOrThrow(id));
        userRepository.flush();
    }

    private Users findOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User " + id + " not found"));
    }
}
