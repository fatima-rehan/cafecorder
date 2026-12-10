package com.cafecorder.service;

import com.cafecorder.dto.SavedCafeDtos.SavedCafeResponse;
import com.cafecorder.exception.OwnPostException;
import com.cafecorder.exception.VisitNotFoundException;
import com.cafecorder.model.AppUser;
import com.cafecorder.model.Cafe;
import com.cafecorder.model.SavedCafe;
import com.cafecorder.repository.CafeRepository;
import com.cafecorder.repository.SavedCafeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavedCafeServiceTest {

    private static final long ME = 1L;

    @Mock
    private SavedCafeRepository saved;

    @Mock
    private CafeRepository cafes;

    @InjectMocks
    private SavedCafeService service;

    private Cafe qahwah() {
        Cafe cafe = new Cafe("Qahwah House", "Dearborn", LocalDate.of(2026, 10, 4), "Iced Yemeni latte",
                new BigDecimal("6.50"), 5);
        cafe.setLocation("22138 Michigan Ave", "Dearborn", 42.3, -83.2);
        cafe.setPhoto("k1", null);
        return cafe;
    }

    @Test
    void savingCopiesTheCafeFromTheSharedPost() {
        when(cafes.findByIdAndSharedTrue(23L)).thenReturn(Optional.of(qahwah()));
        when(saved.findByUserIdAndNameIgnoreCaseAndNeighbourhoodIgnoreCase(ME, "Qahwah House", "Dearborn"))
                .thenReturn(Optional.empty());
        when(saved.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SavedCafeResponse result = service.save(ME, 23L);

        assertThat(result.name()).isEqualTo("Qahwah House");
        assertThat(result.city()).isEqualTo("Dearborn");
        assertThat(result.address()).isEqualTo("22138 Michigan Ave");
        assertThat(result.photoUrl()).isEqualTo("/api/photos/k1/thumb");
    }

    @Test
    void savingACafeThatIsAlreadyOnTheListKeepsTheOneEntry() {
        Cafe cafe = qahwah();
        when(cafes.findByIdAndSharedTrue(23L)).thenReturn(Optional.of(cafe));
        when(saved.findByUserIdAndNameIgnoreCaseAndNeighbourhoodIgnoreCase(ME, "Qahwah House", "Dearborn"))
                .thenReturn(Optional.of(new SavedCafe(ME, cafe)));

        service.save(ME, 23L);

        verify(saved, never()).save(any());
    }

    @Test
    void aPrivatePostCannotBeSaved() {
        when(cafes.findByIdAndSharedTrue(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.save(ME, 7L)).isInstanceOf(VisitNotFoundException.class);
        verifyNoInteractions(saved);
    }

    @Test
    void youCannotSaveYourOwnPost() {
        AppUser me = new AppUser("me@example.com", "Me", "hash");
        ReflectionTestUtils.setField(me, "id", ME);
        Cafe mine = qahwah();
        mine.setUser(me);
        when(cafes.findByIdAndSharedTrue(23L)).thenReturn(Optional.of(mine));

        assertThatThrownBy(() -> service.save(ME, 23L)).isInstanceOf(OwnPostException.class);
        verifyNoInteractions(saved);
    }

    @Test
    void removingOnlyTouchesYourOwnList() {
        service.remove(ME, 9L);

        verify(saved).deleteByIdAndUserId(9L, ME);
    }
}
