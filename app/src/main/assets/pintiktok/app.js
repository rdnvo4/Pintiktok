const $=id=>document.getElementById(id);
const KEY="pintiktok.shared.config.v1";
function readConfig(){return {profileName:"Pintiktok LIVE",revision:1,product:{selectionMode:"ordinal",productIndex:Math.max(1,Math.min(50,Number($("productIndex").value)||1)),identityLock:$("identityLock").checked,identityFingerprint:$("identity").value.trim()||null},schedule:{pinSeconds:Math.max(3,Math.min(3600,Number($("pinSeconds").value)||20)),unpinWaitSeconds:Math.max(1,Math.min(300,Number($("unpinSeconds").value)||2))},safety:{dryRun:$("dryRun").checked,verifyBeforeAction:$("verify").checked,verifyAfterAction:$("verify").checked,pauseOnCaptcha:$("captcha").checked,stopOnUiChange:true}}}
function show(config){$("mode").textContent=config.safety.dryRun?"CHẠY THỬ":"CẤU HÌNH THAO TÁC";$("target").textContent="#"+config.product.productIndex;$("cycle").textContent=config.schedule.pinSeconds+"s / "+config.schedule.unpinWaitSeconds+"s"}
function apply(c){$("productIndex").value=c.product.productIndex;$("identityLock").checked=c.product.identityLock;$("identity").value=c.product.identityFingerprint||"";$("pinSeconds").value=c.schedule.pinSeconds;$("unpinSeconds").value=c.schedule.unpinWaitSeconds;$("dryRun").checked=c.safety.dryRun;$("verify").checked=c.safety.verifyBeforeAction;$("captcha").checked=c.safety.pauseOnCaptcha;show(c)}
function save(){const c=readConfig();localStorage.setItem(KEY,JSON.stringify(c));show(c);$("message").textContent="Đã lưu cấu hình trên thiết bị này.";return c}
$("save").addEventListener("click",save);
$("export").addEventListener("click",()=>{const c=save();$("json").hidden=false;$("json").textContent=JSON.stringify(c,null,2)});
$("minus").addEventListener("click",()=>{$("productIndex").value=Math.max(1,(Number($("productIndex").value)||1)-1);show(readConfig())});
$("plus").addEventListener("click",()=>{$("productIndex").value=Math.min(50,(Number($("productIndex").value)||1)+1);show(readConfig())});
["productIndex","pinSeconds","unpinSeconds","identityLock","identity","dryRun","verify","captcha"].forEach(id=>$(id).addEventListener("change",()=>show(readConfig())));
try{const old=localStorage.getItem(KEY);if(old)apply(JSON.parse(old));else show(readConfig())}catch(e){show(readConfig())}

let toolRunning=false;
function setToolState(running,message){
  toolRunning=running;
  $("toolBadge").textContent=running?"ĐANG CHẠY THỬ":"ĐANG DỪNG";
  $("toolBadge").classList.toggle("running",running);
  $("startTool").disabled=running;
  $("stopTool").disabled=!running;
  $("toolStatus").textContent=message;
}
$("startTool").addEventListener("click",()=>{
  const c=save();
  if(!c.safety.dryRun){
    setToolState(false,"Chưa thể chạy thao tác thật: bộ nhận diện sản phẩm và xác minh trạng thái ghim chưa được kết nối. Hãy bật Chế độ chạy thử.");
    $("dryRun").checked=true;
    return;
  }
  if(c.product.identityLock && !c.product.identityFingerprint){
    setToolState(false,"Chưa có thông tin khóa danh tính. Hãy nhập tên/đặc điểm sản phẩm hoặc tắt khóa danh tính trong lúc kiểm tra giao diện.");
    return;
  }
  setToolState(true,"Phiên chạy thử đã bắt đầu. Pintiktok đang giữ cấu hình và trạng thái phiên; chưa gửi thao tác ghim/bỏ ghim.");
});
$("stopTool").addEventListener("click",()=>setToolState(false,"Đã dừng phiên tool."));
