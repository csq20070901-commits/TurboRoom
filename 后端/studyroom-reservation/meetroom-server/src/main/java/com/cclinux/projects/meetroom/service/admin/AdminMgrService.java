package com.cclinux.projects.meetroom.service.admin;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cclinux.framework.core.domain.PageParams;
import com.cclinux.framework.core.domain.PageResult;
import com.cclinux.framework.core.mapper.UpdateWhere;
import com.cclinux.framework.core.mapper.Where;
import com.cclinux.projects.meetroom.mapper.AdminMapper;
import com.cclinux.projects.meetroom.model.AdminModel;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import com.cclinux.framework.exception.AppException;
import com.cclinux.framework.helper.PasswordHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;
import java.util.Map;

/**
 * @Notes: 后台管理员模块
 * @Author: cclinux0730 (weixin)
 * @Date:  2/16 9:35
 * @Ver: ccminicloud-framework 3.2.1
 */

@Service("MeetRoomAdminMgrService")
public class AdminMgrService extends BaseMyAdminService {
    @Resource(name = "MeetRoomAdminMapper")
    private AdminMapper adminMapper;

    @Resource private JdbcTemplate db;

    private void managementLock() { db.queryForObject("SELECT id FROM meetroom_admin_mutex WHERE id=1 FOR UPDATE", Long.class); }
    private AdminModel actor(long id) {
        AdminModel a=adminMapper.getOne(id);
        if(a==null || a.getAdminStatus()!=1) throw new AppException("管理员不可用");
        return a;
    }
    private void permitted(AdminModel a,int type) {
        if(!Set.of(0,1,9).contains(type)) throw new AppException("管理员角色无效");
        if(a.getAdminType()!=1 && !(a.getAdminType()==0 && type==9)) throw new AppException("无权管理该角色");
    }
    private AdminModel target(long id,long aid) {
        AdminModel a=actor(aid), t=actorOrStopped(id); permitted(a,t.getAdminType()); return t;
    }
    private AdminModel actorOrStopped(long id) {
        AdminModel a=adminMapper.getOne(id); if(a==null) throw new AppException("管理员不存在"); return a;
    }
    private void keepSuper(AdminModel t,int type,int status) {
        if(t.getAdminType()==1 && t.getAdminStatus()==1 && (type!=1 || status!=1) && db.queryForObject("SELECT COUNT(*) FROM meetroom_admin WHERE ADMIN_TYPE=1 AND ADMIN_STATUS=1",Integer.class)<=1) throw new AppException("必须保留至少一个有效超级管理员");
    }
    private void uniqueName(String name,Long id) {
        if(db.queryForObject("SELECT COUNT(*) FROM meetroom_admin WHERE ADMIN_NAME=? AND ADMIN_ID<>?",Integer.class,name,id==null?0:id)>0) throw new AppException("管理账号已存在");
    }
    private void audit(long aid,long id,String action) { db.update("INSERT INTO meetroom_admin_audit(actor_id,target_id,action,created_at) VALUES(?,?,?,?)",aid,id,action,System.currentTimeMillis()); }
    private void invalidate(long id) { db.update("UPDATE meetroom_admin SET auth_version=auth_version+1 WHERE ADMIN_ID=?",id); }


    /**
     * 管理员列表
     */
    public PageResult getMgrList(Long adminId, PageParams pageRequest) {
        Where<AdminModel> whereAdmin = new Where<>();
        whereAdmin.eq("ADMIN_ID", adminId);
        whereAdmin.eq("ADMIN_STATUS", AdminModel.STATUS.NORMAL);
        whereAdmin.in("ADMIN_TYPE", AdminModel.TYPE.COMM, AdminModel.TYPE.SUPER);
        AdminModel admin = adminMapper.getOne(whereAdmin);
        if (ObjectUtil.isEmpty(admin)) this.appError("管理员不存在");

        Where<AdminModel> where = new Where<>();

        if (admin.getAdminType() == AdminModel.TYPE.COMM) { //普通管理员只能管理其他管理员
            where.eq("ADMIN_TYPE", AdminModel.TYPE.OTHTER);
        }

        // 关键字查询
        String search = pageRequest.getSearch();
        if (StrUtil.isNotEmpty(search)) {
            where.and(
                    wrapper -> {
                        wrapper.or().like("ADMIN_NAME", search);
                        wrapper.or().like("ADMIN_PHONE", search);
                        wrapper.or().like("ADMIN_DESC", search);
                    }
            );
        }

        // 条件查询
        String sortType = pageRequest.getSortType();
        String sortVal = pageRequest.getSortVal();
        if (StrUtil.isNotEmpty(sortType) && StrUtil.isNotEmpty(sortVal)) {
            switch (sortType) {
                case "status": {
                    where.eq("ADMIN_STATUS", Convert.toInt(sortVal));
                    break;
                }
                case "type": {
                    where.eq("ADMIN_TYPE", Convert.toInt(sortVal));
                    break;
                }
            }

        }

        // 排序
        where.orderByDesc("ADMIN_ID");


        Page page = new Page(pageRequest.getPage(), pageRequest.getSize());
        return adminMapper.getPageList(page, where, "ADMIN_ID,ADMIN_NAME,ADMIN_STATUS,ADMIN_PHONE,ADMIN_TYPE," +
                "ADMIN_LOGIN_CNT,ADMIN_LOGIN_TIME,ADMIN_DESC,ADD_TIME");
    }

    /** Compatibility delete endpoint performs a reversible disable and keeps audit history. */
    @Transactional
    public void delMgr(Long id, Long myAdminId) { statusMgr(id,0,myAdminId); }

    @Transactional
    public void insertMgr(AdminModel admin,long aid) {
        managementLock(); permitted(actor(aid),admin.getAdminType()); uniqueName(admin.getAdminName(),null);
        admin.setAdminId(null); admin.setAdminStatus(1); admin.setAdminPassword(PasswordHelper.encode(admin.getAdminPassword()));
        adminMapper.add(admin); audit(aid,admin.getAdminId(),"CREATE");
    }

    @Transactional
    public void editMgr(AdminModel admin,long aid) {
        managementLock(); AdminModel old=target(admin.getAdminId(),aid); permitted(actor(aid),admin.getAdminType());
        keepSuper(old,admin.getAdminType(),old.getAdminStatus()); uniqueName(admin.getAdminName(),admin.getAdminId());
        UpdateWhere<AdminModel> u=new UpdateWhere<>(); u.eq("ADMIN_ID",admin.getAdminId());
        u.set("ADMIN_NAME",admin.getAdminName()); u.set("ADMIN_DESC",admin.getAdminDesc()); u.set("ADMIN_PHONE",admin.getAdminPhone()); u.set("ADMIN_TYPE",admin.getAdminType());
        if(StrUtil.isNotBlank(admin.getAdminPassword()))u.set("ADMIN_PASSWORD",PasswordHelper.encode(admin.getAdminPassword()));
        adminMapper.edit(u); invalidate(admin.getAdminId()); audit(aid,admin.getAdminId(),"EDIT");
    }

    public Map<String,Object> getMgrDetail(long id,long aid) {
        target(id,aid); return adminMapper.getOneMap(id,"ADMIN_ID,ADMIN_TYPE,ADMIN_STATUS,ADMIN_NAME,ADMIN_DESC,ADMIN_PHONE");
    }

    @Transactional
    public void pwdMgr(long adminId,String oldPassword,String password) {
        managementLock(); AdminModel current=actor(adminId);
        if(!PasswordHelper.matches(oldPassword,current.getAdminPassword())) throw new AppException("旧密码错误");
        if(PasswordHelper.matches(password,current.getAdminPassword())) throw new AppException("新密码不能与旧密码相同");
        db.update("UPDATE meetroom_admin SET ADMIN_PASSWORD=?,auth_version=auth_version+1 WHERE ADMIN_ID=?",PasswordHelper.encode(password),adminId);
        audit(adminId,adminId,"PASSWORD_CHANGE");
    }

    @Transactional
    public void statusMgr(long id,int status,long aid) {
        if(status!=0 && status!=1)throw new AppException("状态无效");
        managementLock(); AdminModel old=target(id,aid); keepSuper(old,old.getAdminType(),status);
        if(id==aid && status==0) throw new AppException("不能停用当前登录账号");
        db.update("UPDATE meetroom_admin SET ADMIN_STATUS=?,auth_version=auth_version+1 WHERE ADMIN_ID=?",status,id);
        audit(aid,id,status==1?"ENABLE":"DISABLE");
    }
}
