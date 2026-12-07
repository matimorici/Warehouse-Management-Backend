package big_three.wms.service;

import java.time.LocalDateTime;
import org.mockito.ArgumentCaptor;
import big_three.wms.repository.UbicacionReactivacionRepository;
import big_three.wms.model.UbicacionReactivacion;
import big_three.wms.dto.LocationCreateDTO;
import big_three.wms.dto.LocationResponseDTO;
import big_three.wms.model.Location;
import big_three.wms.repository.LocationRepository;
import big_three.wms.security.CurrentUserProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LocationServiceTest {

    @Mock
    private LocationRepository locationRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private UbicacionReactivacionRepository ubicacionReactivacionRepository;

    @InjectMocks
    private LocationService locationService;

    private LocationCreateDTO dto(String name) {
        LocationCreateDTO dto = new LocationCreateDTO();
        dto.setName(name);
        return dto;
    }

    private Location location(Long id, String name) {
        Location location = new Location();
        location.setId(id);
        location.setName(name);
        return location;
    }

    @Test
    void create_success_returnsDto() {
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> {
            Location saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        LocationResponseDTO response = locationService.create(dto("Galpón Oeste"));

        assertEquals(1L, response.getId());
        assertEquals("Galpón Oeste", response.getName());
    }

    @Test
    void findAll_returnsOnlyActiveLocations() {
        when(locationRepository.findByDeletedDateTimeIsNull())
                .thenReturn(List.of(location(1L, "Galpón Oeste")));

        List<LocationResponseDTO> response = locationService.findAll();

        assertEquals(1, response.size());
        assertEquals(1L, response.get(0).getId());
        assertEquals("Galpón Oeste", response.get(0).getName());
        verify(locationRepository).findByDeletedDateTimeIsNull();
        verify(locationRepository, never()).findAll();
    }

    @Test
    void findById_notFound_throws() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> locationService.findById(99L));
    }

    @Test
    void findById_deletedLocationIsTreatedAsNotFound() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class, () -> locationService.findById(1L));

        assertEquals("Ubicación no encontrada", ex.getMessage());
    }

    @Test
    void findById_success_returnsDto() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(1L))
                .thenReturn(Optional.of(location(1L, "Galpón Oeste")));

        LocationResponseDTO response = locationService.findById(1L);

        assertEquals(1L, response.getId());
        assertEquals("Galpón Oeste", response.getName());
    }
    @Test
    void update_success_updatesFields() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(1L))
                .thenReturn(Optional.of(location(1L, "Galpón Oeste")));
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> inv.getArgument(0));

        LocationResponseDTO response = locationService.update(1L, dto("Galpón Este"));

        assertEquals("Galpón Este", response.getName());
    }
    @Test
    void update_notFound_throws() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> locationService.update(99L, dto("Galpón Este")));
        verify(locationRepository, never()).save(any());
    }

    @Test
    void deleteById_notFound_throws() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(99L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> locationService.deleteById(99L));
        verify(locationRepository, never()).save(any());
        verify(locationRepository, never()).deleteById(any());
    }

    @Test
    void deleteById_deletedLocationIsTreatedAsNotFound() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(1L)).thenReturn(Optional.empty());

        RuntimeException ex = assertThrows(RuntimeException.class, () -> locationService.deleteById(1L));

        assertEquals("Ubicación no encontrada para eliminar", ex.getMessage());
        verify(locationRepository, never()).save(any());
    }

    @Test
    void deleteById_locationWithActiveProducts_throws() {
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(1L))
                .thenReturn(Optional.of(location(1L, "Galpón Oeste")));
        when(locationRepository.existsActiveProductCurrentlyInLocation(1L)).thenReturn(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> locationService.deleteById(1L));

        assertEquals("No se puede dar de baja una ubicación que contiene productos", ex.getMessage());
        verify(locationRepository, never()).save(any());
        verify(currentUserProvider, never()).requireCurrentUserId();
    }

    @Test
    void deleteById_emptyLocation_setsDeletedFieldsAndSaves() {
        Location location = location(1L, "Galpón Oeste");
        when(locationRepository.findByIdAndDeletedDateTimeIsNull(1L)).thenReturn(Optional.of(location));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(2L);

        locationService.deleteById(1L);

        assertNotNull(location.getDeletedDateTime());
        assertEquals(2L, location.getIdDeletedByUser());
        verify(locationRepository).save(location);
        verify(locationRepository, never()).deleteById(any());
    }

    @Test
    void reactivar_deletedLocation_clearsBajaAndRecordsHistory() {
        Location borrada = location(1L, "Estante 1");
        borrada.setDeletedDateTime(LocalDateTime.of(2026, 3, 1, 10, 0));
        borrada.setIdDeletedByUser(2L);
        when(locationRepository.findById(1L)).thenReturn(Optional.of(borrada));
        when(currentUserProvider.requireCurrentUserId()).thenReturn(7L);
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> inv.getArgument(0));

        LocationResponseDTO response = locationService.reactivar(1L);

        assertEquals(1L, response.getId());
        assertNull(borrada.getDeletedDateTime());
        assertNull(borrada.getIdDeletedByUser());
        ArgumentCaptor<UbicacionReactivacion> captor = ArgumentCaptor.forClass(UbicacionReactivacion.class);
        verify(ubicacionReactivacionRepository).save(captor.capture());
        assertEquals(1L, captor.getValue().getIdUbicacion());
        assertEquals(2L, captor.getValue().getIdUsuarioBajaAnterior());
        assertEquals(7L, captor.getValue().getIdUsuarioReactivacion());
    }

    @Test
    void reactivar_activeLocation_throws() {
        when(locationRepository.findById(1L)).thenReturn(Optional.of(location(1L, "Estante 1")));

        assertThrows(IllegalArgumentException.class, () -> locationService.reactivar(1L));
        verify(ubicacionReactivacionRepository, never()).save(any());
    }
}
