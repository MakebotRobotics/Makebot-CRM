package com.makebot.crm.common.exception;
public class ConcurrentModificationAppException extends RuntimeException { public ConcurrentModificationAppException(){super("The record version is stale");} }
