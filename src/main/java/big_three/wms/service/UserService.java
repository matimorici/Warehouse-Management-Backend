package big_three.wms.service;

import big_three.wms.util.Cuil;
import big_three.wms.exception.NotFoundException;
import big_three.wms.model.User;
import big_three.wms.dto.UserCreateDTO;
import big_three.wms.dto.UserResponseDTO;
import big_three.wms.exception.InvalidCredentialsException;
import big_three.wms.model.Role;
import big_three.wms.repository.UserRepository;
import big_three.wms.security.CurrentUserProvider;
import jakarta.transaction.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;


@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserProvider currentUserProvider;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       CurrentUserProvider currentUserProvider) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.currentUserProvider = currentUserProvider;
    }

    public UserResponseDTO create(UserCreateDTO dto) {
        // Mismo formato siempre (XX-XXXXXXXX-X): con y sin guiones son el mismo CUIL.
        String cuil = Cuil.normalizar(dto.getCuil());
        if (userRepository.existsByCuil(cuil)) {
            throw new IllegalArgumentException(
                    "Ya existe un usuario con ese CUIL (puede estar dado de baja): " + cuil);
        }

        User u = new User();
        u.setNombre(dto.getNombre());
        u.setApellido(dto.getApellido());
        u.setCuil(cuil);
        u.setRol(dto.getRol() != null ? dto.getRol() : Role.OPERARIO);
        u.setContrasena(passwordEncoder.encode(dto.getContrasena()));
        User savedUser = userRepository.save(u);
        return convertToResponseDTO(savedUser);
    }

    @Transactional
    public void deleteById(Long id) {
        User u = userRepository.findByIdUsuarioAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado para eliminar"));

        Long currentUserId = currentUserProvider.requireCurrentUserId();
        if (id.equals(currentUserId)) {
            throw new IllegalArgumentException("No podés darte de baja a vos mismo");
        }
        if (u.getRol() == Role.ADMINISTRADOR
                && userRepository.countByRolAndFechaBajaIsNull(Role.ADMINISTRADOR) <= 1) {
            throw new IllegalArgumentException("No se puede dar de baja al último administrador");
        }

        u.setFechaBaja(LocalDateTime.now());
        u.setIdUsuarioBaja(currentUserId);
        userRepository.save(u);
    }

    public List<UserResponseDTO> findAll() {
        return userRepository.findByFechaBajaIsNull().stream()
                .map(this::convertToResponseDTO)
                .collect(Collectors.toList());
    }

    public UserResponseDTO findById(Long id) {
        User u = userRepository.findByIdUsuarioAndFechaBajaIsNull(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        return convertToResponseDTO(u);
    }

    public UserResponseDTO findByCuil(String cuil) {
        User u = userRepository.findByCuilAndFechaBajaIsNull(Cuil.normalizar(cuil))
                .orElseThrow(() -> new InvalidCredentialsException("CUIL o contraseña incorrectos"));
        return convertToResponseDTO(u);
    }


    private UserResponseDTO convertToResponseDTO(User user) {
        UserResponseDTO response = new UserResponseDTO();
        response.setIdUsuario(user.getIdUsuario());
        response.setNombre(user.getNombre());
        response.setApellido(user.getApellido());
        response.setCuil(user.getCuil());
        response.setRol(user.getRol());
        response.setFechaBaja(user.getFechaBaja());
        return response;
    }
}
