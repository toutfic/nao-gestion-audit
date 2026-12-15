package com.calinfo.naoaudit.identity.impl;

import com.calinfo.naoaudit.identity.IdentityProfileEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Persistance interne utilisée dans les transactions de synchronisation et d'administration. */
interface IdentityProfileWriteRepository extends Repository<IdentityProfileEntity, String> {

    /**
     * Un verrou pessimiste seul ne protège pas une ligne encore absente. Spring Data ne dérive
     * pas l'insertion qui ignore un conflit sur le nom de connexion. Cette instruction HQL réserve
     * le nom sans écraser le profil ; le service lie ensuite le sujet sous verrou dans la même transaction.
     */
    @Modifying
    @Query("""
            insert into IdentityProfileEntity (username, displayName, storedRoles, enabled)
            values (:username, :displayName, '', true)
            on conflict (username) do nothing
            """)
    void reserve(String username, String displayName);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<IdentityProfileEntity> findByUsername(String username);
}
