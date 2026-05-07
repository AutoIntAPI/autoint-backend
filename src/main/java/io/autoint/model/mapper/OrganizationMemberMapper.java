package io.autoint.model.mapper;

import io.autoint.model.dto.response.OrganizationMemberResponse;
import io.autoint.model.entity.OrganizationMember;

import java.util.List;

import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface OrganizationMemberMapper {

    OrganizationMemberResponse toResponse(OrganizationMember member);

    List<OrganizationMemberResponse> toResponseList(List<OrganizationMember> members);
}