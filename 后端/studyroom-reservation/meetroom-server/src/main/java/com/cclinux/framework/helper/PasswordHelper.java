package com.cclinux.framework.helper;
import cn.hutool.crypto.digest.DigestUtil;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
public final class PasswordHelper {
    private static final BCryptPasswordEncoder ENCODER=new BCryptPasswordEncoder(12);
    private PasswordHelper(){}
    public static String encode(String raw){if(raw==null || raw.isEmpty() || raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new com.cclinux.framework.exception.AppException("密码不能为空，且 UTF-8 长度不能超过72字节");return ENCODER.encode(raw);}
    public static boolean matches(String raw,String encoded){
        if(raw==null || encoded==null) return false;
        return encoded.startsWith("$2") ? ENCODER.matches(raw,encoded) : encoded.matches("[0-9a-fA-F]{32}") && java.security.MessageDigest.isEqual(DigestUtil.md5Hex(raw).getBytes(java.nio.charset.StandardCharsets.US_ASCII),encoded.toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }
}
