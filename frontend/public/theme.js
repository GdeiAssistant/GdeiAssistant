;(function(){
  var t='system';
  try{t=localStorage.getItem('theme')||'system'}catch(e){}
  var dark=t==='dark'||(t==='system'&&window.matchMedia('(prefers-color-scheme:dark)').matches);
  document.documentElement.setAttribute('data-theme',dark?'dark':'light');
  try{localStorage.removeItem('gdei-theme-accent')}catch(e){}
  var step=1;
  try{var raw=localStorage.getItem('font_scale_step');if(raw!==null){var p=parseInt(raw,10);if(p>=0&&p<=3)step=p}}catch(e){}
  var scales=[0.85,1.0,1.15,1.3];
  document.documentElement.style.fontSize=(16*(scales[step]||1.0))+'px';
})()
