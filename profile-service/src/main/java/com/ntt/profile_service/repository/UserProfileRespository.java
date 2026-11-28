package com.ntt.profile_service.repository;


import com.ntt.profile_service.entity.UserProfile;
import org.springframework.data.domain.Limit;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.List;

@Repository
public interface UserProfileRespository extends Neo4jRepository<UserProfile, String> {
    Optional<UserProfile> findByUserId(String userId);
    Optional<UserProfile> findByUsername(String username);
    @Query("MATCH (u:user_profile) WHERE " +
            "toLower(u.username) CONTAINS toLower($keyword) OR " +
            "toLower(u.firstName) CONTAINS toLower($keyword) OR " +
            "toLower(u.lastName) CONTAINS toLower($keyword) OR " +
            "toLower(coalesce(u.firstName, '') + ' ' + coalesce(u.lastName, '')) CONTAINS toLower($keyword) OR " +
            "toLower(coalesce(u.lastName, '') + ' ' + coalesce(u.firstName, '')) CONTAINS toLower($keyword) " +
            "RETURN u")
    List<UserProfile> searchProfiles(String keyword, Limit limit);
    List<UserProfile> findTop20ByCurrentCity(String city);
    List<UserProfile> findTop20ByOrderByCreatedAtDesc();
    List<UserProfile> findByUserIdIn(List<String> userIds);
}
