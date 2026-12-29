package com.makebot.crm.centre;
import org.springframework.stereotype.Component;

@Component
public class CentreMapper { public CentreDtos.Response toResponse(Centre c){return new CentreDtos.Response(c.getId(),c.getDisplayName(),c.getCentreType(),c.getEmail(),c.getPhone(),c.getAddressLine(),c.getCity(),c.getState(),c.getPostalCode(),c.getManagerName(),c.getNotes(),c.getFranchisee()==null?null:c.getFranchisee().getId(),c.getFranchisee()==null?null:c.getFranchisee().getDisplayName(),c.getStatus(),c.getVersion());} }
