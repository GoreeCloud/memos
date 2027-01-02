import {test} from 'node:test';
import assert from 'node:assert/strict';
import {columnCount} from './masonry.ts';
import {defaults,minimumTileFor,readPreferences} from './preferences.ts';
test('damaged or unknown preferences fall back one by one',()=>{
 for(const bad of [null,'','{','null','[]','3'])assert.deepEqual(readPreferences(bad),defaults);
 assert.deepEqual(readPreferences('{"theme":"dark","tileSize":"giant","preview":"full","tickedLast":false,"welcomed":"yes"}'),{...defaults,theme:'dark',preview:'full',tickedLast:false});
});
test('setup goes on where it stopped, and only known tips are remembered',()=>{
 assert.equal(readPreferences('{"setupStep":2}').setupStep,2);for(const bad of [3,-1,1.5,'1',null])assert.equal(readPreferences(JSON.stringify({setupStep:bad})).setupStep,0);
 assert.deepEqual(readPreferences('{"tipsDone":["pin","pin","nonsense",3,"checklist"],"tipsOff":true}').tipsDone,['checklist','pin']);assert.deepEqual(readPreferences('{"tipsDone":"pin"}').tipsDone,[]);
});
test('the last colors are remembered, and only real ones',()=>{
 assert.deepEqual(readPreferences('{"recentColors":["teal","teal","#e66b73","Bad!",3,null]}').recentColors,['teal','#e66b73']);
 assert.equal(readPreferences(JSON.stringify({recentColors:'abcdefghijkl'.split('')})).recentColors.length,8);assert.deepEqual(readPreferences('{"recentColors":"teal"}').recentColors,[]);
});
test('phones show two columns, or one when wide memos are chosen',()=>{
 for(const width of [320,360,390,430].map(screen=>screen-28)){
  assert.equal(columnCount(width,minimumTileFor('comfortable',width),10),width<306?1:2,String(width));
  assert.equal(columnCount(width,minimumTileFor('wide',width),10),1);
 }
 assert.equal(columnCount(292,minimumTileFor('compact',292),10),2);
 assert.equal(minimumTileFor('comfortable',1200),248);
});
