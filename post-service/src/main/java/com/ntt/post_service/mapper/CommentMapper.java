package com.ntt.post_service.mapper;

import com.ntt.post_service.dto.response.CommentResponse;
import com.ntt.post_service.enitity.Comment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CommentMapper {

    @Mapping(target = "username", ignore = true)
    @Mapping(target = "userAvatar", ignore = true)
    CommentResponse toCommentResponse(Comment comment);
}
