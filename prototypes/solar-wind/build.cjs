// No server or node packages required to open the output file.
const fs = require('node:fs');
const path = require('node:path');
const base = path.join(__dirname, 'src');
const read = name => fs.readFileSync(path.join(base,name),'utf8').trim();
const media = file => {
  const data = fs.readFileSync(path.join(base, 'assets', file)).toString('base64');
  return 'data:' + (file.endsWith('woff2')?'font/woff2':'image/webp') + ';base64,' + data;
};
const logo=read('assets/solar-wind.svg').replace(/\n/g,'');
const symbol=(cls,size)=>logo.replace('<svg ', '<svg class="'+cls+'" aria-hidden="true" width="'+size+'" height="'+size+'" ');
let result = read('shell.html').replace('<!--ENTRY-->',()=>read('login.html')).replace('/*STYLES*/',()=>['style.css','project.css','prism.css','login.css'].map(read).join('\n'))
 .replace('//SCRIPTS',()=>['icons.js','data.js','canvas.js','views.js','sheets.js','app.js','lighting.js','login.js'].map(read).join('\n\n'))
 .replace('<!--LICENCE-->','<!-- Inter, Copyright 2016 The Inter Project Authors (https://github.com/rsms/inter)\n'+read('assets/Inter-OFL.txt').replace(/--+/g,'—')+'\n-->')
 .replace(/@asset\(([^)]+)\)/g, (_,file)=>media(file));
result=result.replace('@headerLogo',()=>symbol('ie-monogram',70)).replace('@navLogo',()=>JSON.stringify(symbol('brand solar',40))).replace('@favicon',()=> 'data:image/svg+xml;base64,'+Buffer.from(logo.replace('currentColor','#101721')).toString('base64'));
fs.mkdirSync(path.join(__dirname,'public'),{recursive:true});
const file = path.join(__dirname,'public/index.html');
fs.writeFileSync(file+'.tmp',result+'\n');
fs.renameSync(file+'.tmp',file);
console.log('IntelliExam · '+ Math.round(fs.statSync(file).size / 1024) +' KiB.');
