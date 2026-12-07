package big_three.wms.service;

import org.mockito.ArgumentCaptor;
import big_three.wms.repository.UsuarioReactivacionRepository;
import big_three.wms.model.UsuarioReactivacion;
import big_three.wms.exception.NotFoundException;
import big_three.wms.exception.UsuarioDadoDeBajaException;
import big_three.wms.dto.UserCreateDTO;
import big_three.wms.dto.UserResponseDTO;
import big_three.wms.exception.InvalidCredentialsException;
import big_three.wms.model.Role;
import big_three.wms.model.User;
import big_three.wms.repository.UserRepository;
import big_three.wms.security.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private UsuarioReactivacionRepository usuarioReactivacionRepository;

    @InjectMocks
    private UserService userService;

    private UserCreateDTO validCreateDto() {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setNombre("Juan");
        dto.setApellido("Perez");
        dto.setCuil("20-12345678-9");
        dto.setContrasena("Password1");
        return dto;
    }

    private User user(Long id, String cuil, String hash) {
        User user = new User();
        user.setIdUsuario(id);
        user.setNombre("Juan");
        user.setApellido("Perez");
        user.setCuil(cuil);
        user.setRol(Role.OPERARIO);
        user.setContrasena(hash);
        return user;
    }

    @Test
    void create_encodesPasswordBeforeSaving() {
        UserCreateDTO dto = validCreateDto();
        when(passwordEncoder.encode(dto.getContrasena())).thenReturn("hashed-bcrypt");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setIdUsuario(1L);
            return saved;
        });

        UserResponseDTO response = userService.create(dto);

        assertNotNull(response);
        assertEquals(1L, response.getIdUsuario());
        assertEquals("Juan", response.getNombre());
        assertEquals(Role.OPERARIO, response.getRol());
        verify(userRepository).save(argThat(u -> "hashed-bcrypt".equals(u.getContrasena())));
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void create_preservesRequestedRole() {
        UserCreateDTO dto = validCreateDto();
        dto.setRol(Role.ADMINISTRADOR);
        when(passwordEncoder.encode(dto.getContrasena())).thenReturn("hashed-bcrypt");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponseDTO response = userService.create(dto);

        assertEquals(Role.ADMINISTRADOR, response.getRol());
        verify(userRepository).save(argThat(u -> u.getRol() == Role.ADMINISTRADOR));
    }

    @Test
    void create_cuilWithoutHyphens_isStoredNormalized() {
        UserCreateDTO dto = validCreateDto();
        dto.setCuil("20123456789");
        when(userRepository.findByCuil("20-12345678-9")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(dto.getContrasena())).thenReturn("hashed-bcrypt");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponseDTO response = userService.create(dto);

        assertEquals("20-12345678-9", response.getCuil());
        verify(userRepository).save(argThat(u -> "20-12345678-9".equals(u.getCuil())));
    }

    @Test
    void create_sameCuilInOtherFormat_isDuplicate() {
        UserCreateDTO dto = validCreateDto();
        dto.setCuil("20123456789");
        when(userRepository.findByCuil("20-12345678-9")).thenReturn(Optional.of(user(5L, "20-12345678-9", "hash")));

        assertThrows(IllegalArgumentException.class, () -> userService.create(dto));
        verify(userRepository, never()).save(any());
    }

    @Test
    void create_duplicateCuil_throws() {
        UserCreateDTO dto = validCreateDto();
        when(userRepository.findByCuil(dto.getCuil())).thenReturn(Optional.of(user(5L, dto.getCuil(), "hash")));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> userService.create(dto));

        assertTrue(ex.getMessage().contains(dto.getCuil()));
        verify(userRepository, never()).save(any());
    }

    @Test
    void create_cuilOfDeletedUser_throwsWithIdToReactivate() {
        UserCreateDTO dto = validCreateDto();
        User borrado = user(5L, dto.getCuil(), "hash");
        borrado.setFechaBaja(LocalDateTime.of(2026, 3, 1, 10, 0));
        when(userRepository.findByCuil(dto.getCuil())).thenReturn(Optional.of(borrado));

        UsuarioDadoDeBajaException ex = assertThrows(UsuarioDadoDeBajaException.class, () -> userService.create(dto));

        assertEquals(5L, ex.getIdUsuario());
        verify(userRepository, never()).save(any());
    }

    @Test
    void reactivar_deletedUser_clearsBajaAndRecordsHistory() {
        User borrado = user(5L, "20-12345678-9", "hash");
        LocalDateTime baja = LocalDateTime.of(2026, 3, 1, 10, 0);
        borrado.setFechaBaja(baja);
        borrado.setIdUsuarioBaja(2L);
        when(userRepository.findById(5L)).thenReturn(Optional.of(borrado));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(1L);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponseDTO response = userService.reactivar(5L);

        assertNull(response.getFechaBaja());
        assertNull(borrado.getFechaBaja());
        assertNull(borrado.getIdUsuarioBaja());
        ArgumentCaptor<UsuarioReactivacion> captor = ArgumentCaptor.forClass(UsuarioReactivacion.class);
        verify(usuarioReactivacionRepository).save(captor.capture());
        assertEquals(5L, captor.getValue().getIdUsuario());
        assertEquals(baja, captor.getValue().getFechaBajaAnterior());
        assertEquals(2L, captor.getValue().getIdUsuarioBajaAnterior());
        assertEquals(1L, captor.getValue().getIdUsuarioReactivacion());
        assertNotNull(captor.getValue().getFechaReactivacion());
    }

    @Test
    void reactivar_activeUser_throws() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user(5L, "20-12345678-9", "hash")));

        assertThrows(IllegalArgumentException.class, () -> userService.reactivar(5L));
        verify(usuarioReactivacionRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void reactivar_unknownUser_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> userService.reactivar(99L));
    }

    @Test
    void findByCuil_existingActiveUser_returnsUserDto() {
        User existing = user(1L, "20-12345678-9", "hash");
        existing.setFechaBaja(null);
        when(userRepository.findByCuilAndFechaBajaIsNull("20-12345678-9")).thenReturn(Optional.of(existing));

        UserResponseDTO response = userService.findByCuil("20-12345678-9");

        assertEquals(1L, response.getIdUsuario());
        assertEquals("20-12345678-9", response.getCuil());
        assertNull(response.getFechaBaja());
        verify(userRepository).findByCuilAndFechaBajaIsNull("20-12345678-9");
    }

    @Test
    void findByCuil_unknownOrDeactivatedCuil_throwsInvalidCredentials() {
        when(userRepository.findByCuilAndFechaBajaIsNull("20-12345678-9")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> userService.findByCuil("20-12345678-9"));
    }

    @Test
    void findAll_returnsOnlyActiveUsers() {
        when(userRepository.findByFechaBajaIsNull())
                .thenReturn(List.of(user(1L, "20-12345678-9", "hash")));

        List<UserResponseDTO> response = userService.findAll();

        assertEquals(1, response.size());
        assertEquals(1L, response.get(0).getIdUsuario());
        verify(userRepository).findByFechaBajaIsNull();
    }

    @Test
    void findById_notFoundOrDeactivated_throws() {
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> userService.findById(99L));
    }

    @Test
    void deleteById_notFoundOrDeactivated_throws() {
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> userService.deleteById(99L));
        verify(userRepository, never()).save(any());
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_existingActiveUser_setsFechaBajaAndSaves() {
        User existing = user(1L, "20-12345678-9", "hash");
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(1L)).thenReturn(Optional.of(existing));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(2L);

        userService.deleteById(1L);

        assertNotNull(existing.getFechaBaja());
        assertEquals(2L, existing.getIdUsuarioBaja());
        verify(userRepository).save(existing);
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_self_throws() {
        User existing = user(1L, "20-12345678-9", "hash");
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(1L)).thenReturn(Optional.of(existing));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(1L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.deleteById(1L));

        assertEquals("No podés darte de baja a vos mismo", ex.getMessage());
        assertNull(existing.getFechaBaja());
        verify(userRepository, never()).save(any());
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_lastActiveAdmin_throws() {
        User admin = user(1L, "20-12345678-9", "hash");
        admin.setRol(Role.ADMINISTRADOR);
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(1L)).thenReturn(Optional.of(admin));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(2L);
        when(userRepository.countByRolAndFechaBajaIsNull(Role.ADMINISTRADOR)).thenReturn(1L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> userService.deleteById(1L));

        assertEquals("No se puede dar de baja al último administrador", ex.getMessage());
        assertNull(admin.getFechaBaja());
        verify(userRepository, never()).save(any());
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_adminWithAnotherActiveAdmin_setsFechaBajaAndSaves() {
        User admin = user(1L, "20-12345678-9", "hash");
        admin.setRol(Role.ADMINISTRADOR);
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(1L)).thenReturn(Optional.of(admin));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(2L);
        when(userRepository.countByRolAndFechaBajaIsNull(Role.ADMINISTRADOR)).thenReturn(2L);

        userService.deleteById(1L);

        assertNotNull(admin.getFechaBaja());
        assertEquals(2L, admin.getIdUsuarioBaja());
        verify(userRepository).save(admin);
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_alreadyDeactivated_throws() {
        User deactivated = user(1L, "20-12345678-9", "hash");
        deactivated.setFechaBaja(LocalDateTime.now().minusDays(1));
        when(userRepository.findByIdUsuarioAndFechaBajaIsNull(1L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> userService.deleteById(1L));
        verify(userRepository, never()).save(any());
        verify(userRepository, never()).deleteById(any());
    }
}
