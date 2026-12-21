export async function studyServer(page, options = {}) {
  await page.addInitScript(() => sessionStorage.setItem('turboroom.cust', JSON.stringify({ id: 1, name: '小林', token: 'study-test' })))
  const rooms = [
    { id: 1, title: '静心自习室', description: '放下杂念，和同学一起安静完成今天的学习计划。', capacity: 40, online: 12 },
    { id: 2, title: '考研同行', description: '每天进步一点，陪你走过备考的每一程。', capacity: 40, online: 8 },
    { id: 3, title: '代码研习社', description: '阅读、编码、复盘，专注解决眼前的一个问题。', capacity: 30, online: 6 },
    { id: 4, title: '晨读与晚修', description: '给阅读留一段完整的时间，让坚持变得自然。', capacity: 30, online: 3 }
  ]
  const state = { room: null, session: null, members: [], today: { focusMs: 0, completedCount: 0 }, checkin: null, history: [], preferences: { dailyGoalMinutes:120,breakMinutes:5,longBreakMinutes:15 }, restUntil: options.rest ? Date.now()+300000 : 0, creditGraceMs: 45000 }
  const attendance = { today: '2026-11-12', checkedIn: false, streak: 2, justCheckedIn: false, days: Array.from({length:7},(_,i)=>({day:`2026-11-${String(i+6).padStart(2,'0')}`,weekday:(i+4)%7+1,signed:i<2})) }
  await page.route('**/meetroom/study/**', async route => {
    const path = new URL(route.request().url()).pathname.replace('/meetroom/study/', '')
    const body = route.request().postDataJSON() || {}
    let data
    if (path === 'rooms') data = rooms
    else if (path === 'attendance') data = attendance
    else if (path === 'attendance/checkin') {
      attendance.checkedIn = true
      attendance.justCheckedIn = true
      attendance.streak += 1
      attendance.days[attendance.days.length-1].signed = true
      data = { ...attendance, days: attendance.days.map(day=>({...day})) }
    }
    else if (path === 'leaderboard') data = [{ userId: 2, name: '小周', focusMs: 4800000, completedCount: 3 }, { userId: 3, name: '阿禾', focusMs: 2700000, completedCount: 1 }]
    else if (path === 'create') { rooms.push({ ...body, id: 5, ownerId: 1, online: 0 }); data = { id: 5 } }
    else if (path === 'room/edit') { Object.assign(rooms.find(r=>r.id===body.id),body); data={id:body.id} }
    else if (path === 'room/close') { rooms.splice(rooms.findIndex(r=>r.id===body.id),1); data={} }
    else if (path === 'records') { const items=state.history.filter(r=>!body.state || r.state===body.state); data={items:items.slice(((body.page||1)-1)*10,(body.page||1)*10),total:items.length,page:body.page||1,size:10} }
    else if (path === 'stats') data={days:Array.from({length:7},(_,i)=>({day:'2026-11-'+String(i+6).padStart(2,'0'),focusMs:i===6?state.today.focusMs:0,completedCount:0})),focusMs:state.today.focusMs,completedCount:state.today.completedCount}
    else {
      if (path === 'join') { state.room = rooms.find(room => room.id === body.roomId); state.members = [{ userId: 1, name: '小林', state: 'ONLINE' }, { userId: 2, name: '小周', state: 'FOCUSING' }] }
      if (path === 'leave') { state.room = null; state.session = null; state.members = [] }
      if (path === 'focus/start') state.session = { id: 101, goal: body.goal, target_ms: body.minutes * 60000, accrued_ms: 0, state: 'RUNNING' }
      if (path === 'focus/control') {
        if (body.action === 'pause') state.session.state = 'PAUSED'
        if (body.action === 'resume') state.session.state = 'RUNNING'
        if (body.action === 'finish') { state.history = [{ id: 101, goal: state.session.goal, targetMs: state.session.target_ms, focusMs: 65000, state: 'ENDED', createdAt: Date.now() }]; state.today.focusMs = 65000; state.session = null }
      }
      if (path === 'rest/skip') state.restUntil=0
      if (path === 'preferences') Object.assign(state.preferences,body)
      if (path === 'checkin') state.checkin = { goal: body.goal, day: '2026-11-12', createdAt: Date.now() }
      data = { ...state, serverNow: Date.now() }
    }
    await route.fulfill({ json: { code: 200, data } })
  })
  return { state, rooms, attendance }
}

