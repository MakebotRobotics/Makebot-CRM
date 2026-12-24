package com.makebot.crm.common.exception;
public class DuplicateException extends RuntimeException { private final Long existingId; public DuplicateException(Long id){super("An active record with the same name and city already exists");existingId=id;} public Long getExistingId(){return existingId;} }
