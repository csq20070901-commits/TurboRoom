package com.cclinux.projects.meetroom.service.admin;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AdminCaptchaServiceTest {
 private final JdbcTemplate db = mock(JdbcTemplate.class);
 private final AdminCaptchaService service = new AdminCaptchaService(db);
 private final String id = "0123456789abcdef0123456789abcdef";
 @Test void everyChallengeContainsUppercaseLowercaseAndDigit() {
  for (int i=0;i<200;i++) {
   String answer=AdminCaptchaService.generateAnswer();
   assertEquals(5,answer.length());
   assertTrue(answer.chars().anyMatch(Character::isUpperCase));
   assertTrue(answer.chars().anyMatch(Character::isLowerCase));
   assertTrue(answer.chars().anyMatch(Character::isDigit));
   assertTrue(answer.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz]{5}"));
  }
 }
 @Test void imageIsPngAndResponseContainsNoAnswer() throws Exception {
  Map<String,Object> result=service.create();
  assertEquals(new HashSet<>(Arrays.asList("captchaId","image","expiresIn")),result.keySet());
  assertTrue(result.get("captchaId").toString().matches("[a-f0-9]{32}"));
  byte[] bytes=Base64.getDecoder().decode(result.get("image").toString().split(",")[1]);
  assertEquals(160,ImageIO.read(new ByteArrayInputStream(bytes)).getWidth());
 }
 @Test void normalizesCaseAndConsumesCorrectAnswer() {
  when(db.queryForList(anyString(),eq(id))).thenReturn(Collections.singletonList(Map.of("answer_hash",AdminCaptchaService.hash(id,"Ab2xY"),"expires_at",System.currentTimeMillis()+120000)));
  assertTrue(service.consume(id," aB2Xy "));
  verify(db).update("DELETE FROM meetroom_admin_captcha WHERE id=?",id);
 }
 @Test void wrongAndExpiredAnswersAreConsumed() {
  when(db.queryForList(anyString(),eq(id))).thenReturn(Collections.singletonList(Map.of("answer_hash",AdminCaptchaService.hash(id,"AB234"),"expires_at",System.currentTimeMillis()+120000)));
  assertFalse(service.consume(id,"WRONG"));
  when(db.queryForList(anyString(),eq(id))).thenReturn(Collections.singletonList(Map.of("answer_hash",AdminCaptchaService.hash(id,"AB234"),"expires_at",0L)));
  assertFalse(service.consume(id,"AB234"));
  verify(db,times(2)).update("DELETE FROM meetroom_admin_captcha WHERE id=?",id);
 }
 @Test void rejectsUnknownAndMalformedChallenges() {
  assertFalse(service.consume(id,"AB234"));
  assertFalse(service.consume("invalid","AB234"));
  assertFalse(service.consume(null,"AB234"));
  verify(db,never()).update(anyString(),eq(id));
 }
}
