package com.makebot.crm.audit;

import com.makebot.crm.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service public class AuditService {
 private final AuditLogRepository logs; private final UserRepository users;
 private final ThreadLocal<Boolean> importing = new ThreadLocal<>();
 public AuditService(AuditLogRepository logs,UserRepository users){this.logs=logs;this.users=users;}
 public void record(String action,String type,Long id,Map<String,Object> oldValues,Map<String,Object> newValues,Authentication auth,HttpServletRequest request){
  if (Boolean.TRUE.equals(importing.get())) return;
  var user=auth==null?null:users.findByEmailIgnoreCase(auth.getName()).orElse(null);
  logs.save(new AuditLog(user,action,type,id,oldValues,newValues,request==null?null:request.getRemoteAddr()));
 }
 public <T> T withoutImportRowAudit(Supplier<T> write) {
  Boolean previous = importing.get();
  importing.set(true);
  try { return write.get(); }
  finally { if (previous == null) importing.remove(); else importing.set(previous); }
 }
}
