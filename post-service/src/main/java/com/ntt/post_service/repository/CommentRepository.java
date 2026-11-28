package com.ntt.post_service.repository;

import com.ntt.post_service.enitity.Comment;
import com.ntt.post_service.enitity.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CommentRepository extends MongoRepository<Comment, String> {
    Page<Comment> findByPostIdAndParentIdIsNull(String postId, Pageable pageable);

    Page<Comment> findByParentId(String parentId, Pageable pageable);

    long countByParentId(String parentId);

    long countByPostId(String postId);
}
