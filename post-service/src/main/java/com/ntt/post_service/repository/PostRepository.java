package com.ntt.post_service.repository;

import com.ntt.common_lib.enums.PostPrivacy;
import com.ntt.post_service.enitity.Post;
import com.ntt.post_service.enums.PostStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;


public interface PostRepository extends MongoRepository<Post, String> {
    Page<Post> findAllByUserIdAndStatusNot(String userId, PostStatus status, Pageable pageable);
    Page<Post> findAllByStatusNot(PostStatus status, Pageable pageable);

    Page<Post> findAllByOrderByCreateDateDesc(Pageable pageable);

    Post getPostsByIdAndStatusNot(String postId, PostStatus status);

    long countByStatus(PostStatus status);

    long countByStatusNot(PostStatus status);

    List<Post> findByUserIdAndStatusNotOrderByCreateDateDesc(String userId, PostStatus status, Pageable pageable);
    List<Post> findByUserIdAndStatusNotAndCreateDateLessThanOrderByCreateDateDesc(
            String userId, PostStatus status, Instant createDate, Pageable pageable);

    List<Post> findByUserIdAndPrivacyAndStatusNotOrderByCreateDateDesc(
            String userId, PostPrivacy privacy, PostStatus status, Pageable pageable);

    List<Post> findByUserIdAndPrivacyAndStatusNotAndCreateDateLessThanOrderByCreateDateDesc(
            String userId, PostPrivacy privacy, PostStatus status, Instant createDate, Pageable pageable);
}
