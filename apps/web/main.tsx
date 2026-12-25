import {createRoot} from 'react-dom/client';
import '@goreecloud/ui/tokens.css';
import './style.css';
import {App} from './app.tsx';
import {startOffline} from './offline.ts';

createRoot(document.getElementById('root')!).render(<App/>);
startOffline();
