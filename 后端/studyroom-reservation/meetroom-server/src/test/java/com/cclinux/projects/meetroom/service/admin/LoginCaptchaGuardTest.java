package com.cclinux.projects.meetroom.service.admin;
import com.cclinux.framework.exception.AppException;
import com.cclinux.projects.meetroom.controller.admin.AdminHomeController;
import com.cclinux.projects.meetroom.controller.cust.PassportController;
import com.cclinux.projects.meetroom.service.cust.PassportService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class LoginCaptchaGuardTest {
 @Test void adminRejectsWrongCaptchaBeforePasswordAuthentication() {
  AdminHomeController controller=new AdminHomeController();
  AdminCaptchaService captcha=mock(AdminCaptchaService.class);
  AdminHomeService auth=mock(AdminHomeService.class);
  ReflectionTestUtils.setField(controller,"adminCaptchaService",captcha);
  ReflectionTestUtils.setField(controller,"adminHomeService",auth);
  Map<String,Object> input=new HashMap<>(Map.of("name","admin","password","123456","captchaId","a".repeat(32),"captchaCode","WRONG"));
  assertThrows(AppException.class,()->controller.adminLogin(input));
  verify(captcha).consume("a".repeat(32),"WRONG");verifyNoInteractions(auth);
 }
 @Test void studentRejectsWrongCaptchaBeforePasswordAuthentication() {
  PassportController controller=new PassportController();
  AdminCaptchaService captcha=mock(AdminCaptchaService.class);
  PassportService auth=mock(PassportService.class);
  ReflectionTestUtils.setField(controller,"captchaService",captcha);
  ReflectionTestUtils.setField(controller,"passportService",auth);
  Map<String,Object> input=new HashMap<>(Map.of("account","student","password","123456","captchaId","a".repeat(32),"captchaCode","WRONG"));
  assertThrows(AppException.class,()->controller.login(input));
  verify(captcha).consume("a".repeat(32),"WRONG");verifyNoInteractions(auth);
 }
}
