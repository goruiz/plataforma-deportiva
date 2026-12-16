package com.platform.backend.modules.sportcomplexes.domain.irepositories;

import com.platform.backend.modules.sportcomplexes.domain.entities.SportComplexesEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ISportComplexRepository {

    SportComplexesEntity save(SportComplexesEntity sportComplex);

    Optional<SportComplexesEntity> findById(UUID id);

    List<SportComplexesEntity> findAllActive();

    Optional<SportComplexesEntity> findActiveById(UUID id);

    /** How many complexes are active, among the ones the caller sees (their organization, unless they are the platform owner). */
    long countActive();

    boolean existsByName(String name);

    boolean existsByNameExcludingId(String name, UUID id);

    void delete(SportComplexesEntity sportComplex);

    void hardDelete(SportComplexesEntity sportComplex);
}
