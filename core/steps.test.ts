import {test} from 'node:test';
import assert from 'node:assert/strict';
import {blank,type Draft} from './model.ts';
import {changeEnd,Steps} from './steps.ts';

const draft=(patch:Partial<Draft>={}):Draft=>({...blank(),...patch});
/** Types letter by letter, with this much time between two letters. */
function type(steps:Steps,from:Draft,text:string,start:number,gap=100):Draft{let now=from,time=start;for(const letter of text){now={...now,body:now.body+letter};steps.note(now,time);time+=gap;}return now;}

test('letters typed without a pause are one step, and a pause begins the next',()=>{
 const start=draft(),steps=new Steps(start);assert.equal(steps.canUndo,false);assert.equal(steps.undo(),null);
 const one=type(steps,start,'Rain ',0),two=type(steps,one,'shell',5_000);
 assert.deepEqual(steps.undo(),one);assert.deepEqual(steps.undo(),start);assert.equal(steps.canUndo,false);assert.equal(steps.undo(),null);
 assert.deepEqual(steps.redo(),one);assert.deepEqual(steps.redo(),two);assert.equal(steps.canRedo,false);assert.equal(steps.redo(),null);
});
test('somebody who never pauses still gets steps',()=>{
 const steps=new Steps(draft());type(steps,draft(),'x'.repeat(200),0);let count=0;while(steps.undo())count++;
 assert.ok(count>=4&&count<=6,count+' steps');
});
test('deleting, a new line, a paste, another field and everything that is not typing are steps of their own',()=>{
 const item=(text:string,done=false)=>({id:'1',text,done}),start=draft({body:'Map',items:[item('Boots')]}),steps=new Steps(start),all=[start];
 for(const next of [draft({...start,body:'Maps'}),draft({...start,body:'Map'}),draft({...start,body:'Map\n'}),draft({...start,body:'Map\nand a long pasted line'}),draft({...start,title:'P'}),
  draft({...start,items:[item('Boots!')]}),draft({...start,items:[item('Boots!',true)]}),draft({...start,items:[item('Boots!',true)],color:'sky'}),draft({...start,items:[item('Boots!',true)],color:'sky',labels:['Travel']}),draft({...start,body:'Map\n- Boots',items:[]})]){steps.note(next,10);all.push(next);}
 for(const before of all.slice(0,-1).reverse())assert.deepEqual(steps.undo(),before);
 assert.equal(steps.canUndo,false);for(const after of all.slice(1))assert.deepEqual(steps.redo(),after);
});
test('a new change after an undo leaves the old way, and no change is no step',()=>{
 const start=draft(),steps=new Steps(start),one=type(steps,start,'a',0);steps.note({...one},1);steps.undo();steps.note(draft(),2);assert.equal(steps.canRedo,true);
 const other=type(steps,start,'b',3);assert.equal(steps.canRedo,false);assert.deepEqual(steps.undo(),start);assert.deepEqual(steps.redo(),other);
});
test('long memos and long days do not fill the memory',()=>{
 const steps=new Steps(draft());for(let i=0;i<1_000;i++)steps.note(draft({color:i%2?'sky':'green',title:String(i)}),i);let count=0;while(steps.undo())count++;assert.equal(count,200);
 const long=new Steps(draft());for(let i=0;i<300;i++)long.note(draft({body:'x'.repeat(99_990)+String(i).padStart(4,'0'),color:i%2?'sky':'green'}),i*5_000);count=0;while(long.undo())count++;assert.ok(count>=38&&count<=40,count+' steps');
});
test('the cursor goes behind what changed',()=>{
 assert.equal(changeEnd('Rain','Rain shell'),10);assert.equal(changeEnd('Rain shell','Rain'),4);assert.equal(changeEnd('a **b** c','a b c'),3);assert.equal(changeEnd('aaa','aaaa'),4);assert.equal(changeEnd('',''),0);assert.equal(changeEnd('one two','one big two'),8);
});
