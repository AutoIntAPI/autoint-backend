package io.autoint.mapper;

import io.autoint.dto.organization.OrganizationMemberResponse;
import io.autoint.entity.OrganizationMember;

import java.util.List;

import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface OrganizationMemberMapper {

    OrganizationMemberResponse toResponse(OrganizationMember member);

    List<OrganizationMemberResponse> toResponseList(List<OrganizationMember> members);
}