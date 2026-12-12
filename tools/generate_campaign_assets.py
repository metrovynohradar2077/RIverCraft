from pathlib import Path
import json, re, math, random
from PIL import Image, ImageDraw, ImageFilter

ROOT=Path(__file__).resolve().parents[1]
RES=ROOT/'src/main/resources'
SPEC=ROOT.parent/'specifications/RiverCraft_Campaign_Scenario.md'
text=SPEC.read_text(encoding='utf-8')
RU={
 'item.rivercraft.campaign_journal':'Журнал «Письма из тихой воды»',
 'item.rivercraft.campaign_cannonball':'Сценическое пушечное ядро',
 'entity.rivercraft.kraken':'Илара — Кракен тихой воды',
 'entity.rivercraft.campaign_npc':'Житель Забытого океана',
 'entity.rivercraft.campaign_object':'Сюжетный объект',
 'entity.rivercraft.campaign_raider':'Дозорное судно',
 'campaign.rivercraft.journal.hint':'ПКМ — текущая цель, письма, улики и воспоминания',
 'campaign.rivercraft.journal.cover':'ПИСЬМА ИЗ ТИХОЙ ВОДЫ\n\nКод экипажа: %s\nУчастников: %s/4\n\nПрогресс общий для команды. Письма и улики хранятся здесь и не занимают инвентарь.',
 'campaign.rivercraft.journal.current':'ТЕКУЩАЯ ЦЕЛЬ\n\n%s\n\n%s',
 'campaign.rivercraft.journal.navigation':'НАВИГАЦИЯ\n\nОстров: %s\nКоординаты центра: %s %s %s\n\nБольшой город с 30 жилыми домами находится только на острове Дозорного маяка. Остальные шесть сюжетных островов — природные, с небольшими сюжетными площадками. Стартовый остров застроен не будет.',
 'campaign.rivercraft.city.0':'Порт «Нереиды»',
 'campaign.rivercraft.city.1':'Дозорный маяк',
 'campaign.rivercraft.city.2':'Остров крушения',
 'campaign.rivercraft.city.3':'Стеклянный рейд',
 'campaign.rivercraft.city.4':'Завеса',
 'campaign.rivercraft.city.5':'Корона',
 'campaign.rivercraft.city.6':'Затонувшая палата',
 'campaign.rivercraft.journal.free':'ЭПИЛОГ ЗАВЕРШЁН\n\nСвободная игра продолжается. Илара живёт у портовой кухни. «Полуночный корсар» доступен экипажу.',
 'campaign.rivercraft.journal.progress':'СВОДКА\n\nГлав: %s/%s\nПортреты: %s/%s\nДоступный корабль: %s\n\nP16 открывается только собственной капитанской печатью.',
 'campaign.rivercraft.journal.no_portraits':'Портреты пока не зарегистрированы. Используйте /campaign register у судовой галереи.',
 'campaign.rivercraft.journal.victory':'ФИНАЛ\n\nПобеда записана. Спасение: %s. Эпилог: %s.',
 'campaign.rivercraft.hud.controls':'%s огонь · %s лампа · %s колокол · R ремонт · N чаша',
 'campaign.rivercraft.hud.rescue':'Кракен повержен — опустите якорь и подайте лестницу',
 'campaign.rivercraft.phase.1':'ЗАХВАТ — стреляйте по светлым суставам',
 'campaign.rivercraft.phase.2':'ТЯГА — включите лампу и откройте корпус',
 'campaign.rivercraft.phase.3':'ПОСЛЕДНИЙ ТРОС — погасите ложный огонь и выждите',
 'campaign.rivercraft.phase.4':'ПОБЕДА',
 'key.rivercraft.campaign_journal':'Журнал кампании',
 'key.rivercraft.campaign_cannon':'Корабельная пушка',
 'key.rivercraft.campaign_lamp':'Сигнальная лампа',
 'key.rivercraft.campaign_bell':'Сигнальный колокол',
 'key.rivercraft.campaign_repair':'Сценический ремонт корпуса',
 'key.rivercraft.campaign_bowl':'Закрыть сигнальную чашу',
 'key.categories.rivercraft':'RiverCraft',
}
quests=[
 ('q01a','Попробуйте порыбачить в Забытом океане','1. Возьмите снасть RiverCraft. 2. Поймайте любую рыбу в Забытом океане.','Первый улов откроет следующий разговор.'),
 ('q01b','Откуда приплыла бутылка?','1. Найдите Альму на центральной улице порта. 2. Поговорите с ней.','Дополнительные метки осматривать не нужно.'),
 ('q01c','Спустите шлюпку','1. Поговорите с Вестой и передайте 5 астральных досок. 2. Спустите полученную шлюпку I на воду.','Якорь и проход буёв не требуются.'),
 ('q02a','Спросите Лука о грузе','1. Найдите Лука в порту. 2. Поговорите с ним о грузе.','Лук стоит на центральной улице.'),
 ('q02b','Зажгите живой огонь','1. Доберитесь до острова Дозорного маяка. 2. Активируйте живой огонь у центральной улицы.','Нужен только один сюжетный огонь.'),
 ('q02c','Верните нижний огонь','1. Найдите Осипа на острове маяка. 2. Покажите ему результат разговором.','Осип завершит главу.'),
 ('q03a','Достаньте груз из лагуны','1. Найдите грузовой замок на острове крушения. 2. Выважите рыбу не дальше 24 блоков от него. 3. Откройте замок.','Сначала рыбалка рядом с замком, затем ПКМ по замку.'),
 ('q03b','Найдите палубную метку','1. Найдите переборку на острове крушения. 2. Откройте её.','Воздуховоды и дополнительные пломбы не требуются.'),
 ('q03c','Получите катер','1. Вернитесь к Весте в порт. 2. Поговорите с ней и получите катер II.','Веста сразу завершит задание.'),
 ('q04a','Пройдите огневую подготовку','1. На Стеклянном рейде сядьте за штурвал корабля II или выше. 2. Уничтожьте учебную цель выстрелом пушки.','Клавиша выстрела указана в подсказке корабля.'),
 ('q04b','Освободите рейд','1. Найдите два дозорных судна у Стеклянного рейда. 2. Уничтожьте оба из корабельной пушки.','Гражданские суда и цепи больше не нужны.'),
 ('q04c','Верните судовой журнал','1. Вернитесь в порт. 2. Откройте сюжетный архив на центральной улице.','Нужен только архив.'),
 ('q05a','Кто ещё отвечает в Завесе?','1. Доберитесь до острова Завесы. 2. Активируйте проход на сюжетной площадке.','Ида подскажет часть истории, но последовательность сигналов не нужна.'),
 ('q05b','Поднимите лампу Рены','1. Найдите лампу Рены в Завесе. 2. Активируйте её.','Проверки маршрутов и шлангов убраны.'),
 ('q05c','Выведите катер из окружения','1. Найдите судно Кроля у Завесы. 2. Уничтожьте его из корабельной пушки.','Предварительные бакены и осмотр корпуса не требуются.'),
 ('q06a','Попадите в Корону','1. Доберитесь до острова Корона. 2. Активируйте рабочий подъёмник.','Нужен только подъёмник.'),
 ('q06b','Откройте нижний архив','1. Найдите четырёх сюжетных утопленников в Короне. 2. Победите всех четырёх.','Задание завершится после последнего утопленника.'),
 ('q06c','Поднимите коронный колокол','1. Найдите коронный колокол на острове. 2. Активируйте его.','Противовесы и промеры не требуются.'),
 ('q07a','Осмотрите следы «Вереска»','1. Доберитесь до Затонувшей палаты. 2. Прочитайте госпитальную ведомость у центральной улицы.','Это главная улика главы.'),
 ('q07b','Кто ещё оставался на плаву?','1. Найдите E07_2 и E07_3. 2. Выставьте корабли: Вереск → Грач → Чайка → Нереида. 3. Выставьте улики 1–2–3 и восстановите вахту.','Единственная сохранённая головоломка вахты.'),
 ('q07c','Получите «Странника бездны»','1. Вернитесь к Весте в порт. 2. Поговорите с ней и получите корабль III.','Испытания и буи не требуются.'),
 ('q08a','Верните Осипу нижнюю вахту','1. Найдите Осипа на острове маяка. 2. Поговорите с ним.','Никаких дополнительных предметов не требуется.'),
 ('q08b','Откройте капитанскую каюту','1. Найдите капитанскую раму на острове крушения. 2. Активируйте её и получите печать и портрет P16.','Рама сразу завершит задание.'),
 ('q08c','Уходите от ложного огня','1. Сядьте на корабль III у Затонувшей палаты. 2. Отплывите более чем на 40 блоков от центра острова.','Промежуточные проходы и безопасные метки убраны.'),
 ('q09a','Соберите все 16 портретов','1. Зарегистрируйте портреты командой /campaign register. 2. Разложите четыре экипажа по столам в Короне.','Вереск: P01 P03 P06 P13. Грач: P04 P05 P09 P14. Чайка: P02 P08 P10 P15. Нереида: P07 P11 P12 P16.'),
 ('q09b','Настройте сигнальную чашу','1. Найдите прозрачную чашу в Короне. 2. Закройте её ПКМ или клавишей N рядом с кораблём.','Бакены и последовательность звонков не нужны.'),
 ('q09c','Найдите финальный рейд','1. Подведите корабль III к финальному знаку в Затонувшей палате. 2. Активируйте знак.','Нужны корабль III, капитанская печать и собранная галерея.'),
 ('q10a','Ответьте на сигнал флота','1. Найдите прозрачную чашу в Затонувшей палате. 2. Закройте её ПКМ или клавишей N рядом с кораблём.','Четыре промежуточных бакена убраны.'),
 ('q10b','Уничтожьте кракена','1. Стреляйте по светлым суставам. 2. Во фазе тяги включите лампу. 3. В последней фазе погасите её. 4. После победы опустите якорь и используйте лестницу.','Победа и спасение Илары — два последовательных действия.'),
 ('q10c','Верните Илару в порт','1. Вернитесь на корабле к порту и остановитесь у причала. 2. Осмотрите памятную раму. 3. Поговорите с Иларой.','Финальный разговор завершит кампанию.'),
]
for q,title,obj,short in quests:
 RU[f'campaign.rivercraft.{q}.title']=title
 RU[f'campaign.rivercraft.{q}.objective']=obj
 RU[f'campaign.rivercraft.{q}.short']=short
letters=re.findall(r'\*\*L(\d\d) · ([^*]+)\*\*\n\n((?:>.*\n(?:>\n)?)+)',text)
for num,meta,body in letters:
 title=meta.strip()
 clean=[]
 for line in body.splitlines():
  if line=='>':clean.append('')
  elif line.startswith('> '):clean.append(line[2:])
 RU[f'campaign.rivercraft.l{num}.title']=f'L{num} · {title}'
 RU[f'campaign.rivercraft.l{num}.text']='\n\n'.join(clean).strip()
for match in re.finditer(r'^- \*\*(D\d+) · ([^*]+)\.\*\* (.+?)(?=\n- \*\*D|\n\n##|\Z)',text,re.M|re.S):
 ident,meta,body=match.groups();RU[f'campaign.rivercraft.dialog.{ident}']=f'D{ident} · {meta}\n\n'+body.strip()
RU['campaign.rivercraft.dialog.D11a']='«Тасю. Она считала, что всё важное на свете обсуждают за столом. Я ей верю».'
RU['campaign.rivercraft.dialog.D11b']='«Когда сама выберу погоду. Пока хочу починить этот зонт».'
RU['campaign.rivercraft.dialog.D11c']='«У причала оставляют место тем, кто ещё идёт. У стола, думаю, можно поставить одну скамейку для всех».'
memories={
 'HEATH':'За день до шторма. Лада: «Кто привязал кружку?» Лина: «Вчера она заехала тебе в бровь». Агна: «Травму записывать?» Сива молча придвигает Ладе сахар.',
 'ROOK':'За день до шторма. Эва снимает с Нилы мерку для наушников. Нила: «Если я тебя в них услышу, верну». Дара смеётся. Вера отбивает отбой.',
 'GULL':'За день до шторма. Рена вкручивает заслонку вслепую. Одра гасит свет. Мира в темноте проливает чай. Лея: «Теперь слышно, где у нас кружки».',
 'NEREIDA':'За день до шторма. Мая просит Илару не двигаться. Тася проносит горячий хлеб. Юна ловит карандаш, и Мая оставляет на портрете маленькую улыбку.'}
for ship,memory in memories.items():
 RU[f'campaign.rivercraft.m09_{ship.lower()}']=memory
 RU[f'campaign.rivercraft.dialog.M09_{ship}']=memory
calls=['«Вереск». Лада, Агна, Лина, Сива.','«Грач». Эва, Дара, Нила, Вера.','«Чайка». Одра, Лея, Рена, Мира.','«Нереида». Тася, Юна, Мая. Илара.\n\nВахта окончена. Трос пуст. Отпусти.']
for i,call in enumerate(calls,1):RU[f'campaign.rivercraft.dialog.CALL{i}']=call
names=['Лада Вет','Одра Лунь','Агна Рет','Дара Крей','Эва Рой','Сива Норд','Тася Клин','Лея Веж','Нила Скрог','Рена Мат','Мая Черн','Юна Соль','Лина Стебель','Вера Тиш','Мира Таль','Илара Вейн']
for i,name in enumerate(names,1):RU[f'campaign.rivercraft.p{i:02d}']=name
npcs={'N_LUK':'Лук, портовый рыбак','N_ALMA':'Альма, хозяйка кухни','N_OSIP':'Осип, смотритель маяка','N_VES':'Веста, верфь','N_ROAN':'Роан, канонир','N_MARA':'Мара, архивистка','N_YAR':'Яр, водолаз','N_FERRY':'Ида, паромщица','N_KROL':'Кроль','N_SAEL':'Саэль','N_ILARA':'Илара Вейн'}
for role,name in npcs.items():RU[f'campaign.rivercraft.npc.{role}']=name
object_names={'post':'Почтовая свая','sign':'Печать кухни','buoy':'Створный буй','ship_log':'Шкиперский журнал','key_tag':'Бирка «Нереиды»','light_echo':'Свет или отражение','ladder_mount':'Крепление лестницы','guard':'Караулка','lens':'Линза Юны','lower_fire':'Нижний огонь','upper_fire':'Верхний огонь','reef_buoy':'Обратная отметка','cargo_lock':'Замок «Nereida»','air_pipe':'Воздуховод','tube':'Тубус Маи','seal':'Пломба верфи','bulkhead':'Переборка','mount_ii':'Крепление катера','moving_target':'Движущаяся мишень','repair_drill':'Учебный ремонт','civilian':'Гражданское судно','chain':'Буксирная цепь','guard_journal':'Журнал гауптвахты','sounding':'Промерный лист','pennant':'Вымпел «Грача»','archive':'Архив Рейда','signal_short':'Короткий сигнал','signal_long':'Длинный сигнал','veil_gate':'Проход Завесы','veil_mark':'Исправленная веха','tide_route':'Приливный маршрут','hose':'Воздушный шланг','lamp_parts':'Лампа Рены','dry_test':'Сухая камера','water_test':'Подводная проба','exit':'Проход кордона','false_beacon':'Ложный бакен','hull_check':'Осмотр корпуса','street_level':'Уровень улицы','lift':'Рабочий подъёмник','gate_gear':'Привод створок','pump':'Откачка сектора','counterweight':'Противовес','archive_chain':'Буксирная цепь','counterweight_assembly':'Система противовесов','crown_bell':'Коронный колокол','bell_mode':'Режим колокола','crown_sounding':'Промер Сивы','hospital_record':'Госпитальная ведомость','mug_loop':'Кружка и петля','token_register':'Регистр жетонов','e07_1':'E07_1 · скоба','e07_2':'E07_2 · дощечка','e07_3':'E07_3 · лист Юны','pennant_slot':'Гнездо вымпела','evidence_slot':'Зажим свидетельства','watch_restore':'Восстановить вахту','mount_iii':'Крепление «Странника»','target':'Учебная цель','dock':'Место швартовки','signal_glass':'Сигнальное стекло','boatman_journal':'Журнал лодочника','stern_sounding':'Кормовой промер','channel':'Шурф','lure_bell':'Звуковая приманка','captain_frame':'Капитанская рама','yuna_pin':'Булавка Юны','ilara_scrap':'Лоскут Илары','safe_passage':'Действительный проход','safe_water':'Безопасная вода','gallery_table':'Стол экипажа','tone_buoy':'Настроечный бакен','bell_bowl':'Прозрачная чаша','battle_prep':'Смотр экипажа','final_marker':'Финальный знак','call_buoy':'Бакен сигнала','rescue_ladder':'Спасательная лестница','return_port':'Общий порт','memorial_frame':'Памятная рама'}
for kind,name in object_names.items():RU[f'campaign.rivercraft.object.{kind}']=name
RU['campaign.rivercraft.raider.dummy']='Учебный манекен'
RU['campaign.rivercraft.raider.patrol']='Дозорное судно'
RU['campaign.rivercraft.raider.krol']='Судно Кроля'
messages={
 'cargo_hooked':'Груз поднят. Теперь откройте замок «Nereida».','need_marks':'Сначала осмотрите сваю и обе метки.','need_wood':'Для заказа нужно 5 астральных досок.','need_log':'Сверьте журнал и бирку.','need_trade':'Нужна подтверждённая сделка с портовым рыбаком.','need_lights':'Осип ждёт оба зажжённых огня.','need_mounts':'Сначала установите три крепления.','catch_between_posts':'Сначала выважите рыбу у грузового поля.','echo_only':'Это запаздывающее эхо. Живой огонь — второй.','wrong_echo':'Пока слышен только отклик стены.','listen_first':'Сначала послушайте образец паромщицы.','wall_echo':'Стена повторила старый сигнал. Теперь ДКК.','living_answer':'Это живой ответ паромщицы.','wrong_signal':'Последовательность не совпала. Попробуйте снова.','approximate_sounding':'Этот промер приблизительный. Нужны две точные отметки.','need_evidence':'Сначала найдите оба недостающих свидетельства.','watch_tow':'Посмотри, с чьей кормы сорвана щепа. Чей буксир был ещё цел?','watch_gull':'Так «Чайка» затонула раньше записи Леи. Перечитай E07_2.','watch_nereida':'Кто отвечал с воды, когда огонь «Чайки» погас?','watch_incomplete':'На столе ещё есть пустые гнёзда.','pennant_changed':'Вымпел в гнезде изменён.','evidence_changed':'Свидетельство в зажиме изменено.','distract_tentacle':'Сначала отвлеките щупальце колоколом.','tentacle_distracted':'Щупальце ответило на низкий звон.','missing_portrait':'Для этого стола не хватает зарегистрированного портрета.','memory_unlocked':'Воспоминание экипажа записано в журнал.','need_tier3':'Рядом нужен привязанный к команде корабль III.','final_requirements':'Нужны III, печать капитана и все четыре группы портретов.','four_calls':'Сначала назовите экипажи у четырёх бакенов.','crew_names':'Экипаж назван по именам. Ответ записан.','kraken_alive':'Кракен ещё жив. Лестница появится после победы.','anchor_rescue':'Остановитесь у лестницы и опустите якорь.','victory':'Победа сохранена. Подайте Иларе лестницу.','rescue':'Илара на борту. Курс на общий порт.','helm_only':'Действие доступно рулевому корабля.','cannon_cooldown':'Пушка перезаряжается.','no_cannon':'Эта пушка ещё не доступна экипажу.','no_target':'В секторе борта нет разрешённой цели.','lamp_on':'Сигнальная лампа открыта.','lamp_off':'Сигнальная лампа закрыта.','repair_cooldown':'Ремонтная партия ещё не готова.','repair_done':'Корпус укреплён.','need_victory':'Требуется зафиксированная победа вашей команды.','registered':'Инвентарь и рамки корабля проверены.','joined':'Вы присоединились к экипажу.','left':'Вы покинули экипаж.','invited':'Приглашение отправлено на 5 минут.','not_leader':'Только лидер может приглашать.','full':'В экипаже уже четыре игрока.','already':'Игрок уже в этом экипаже.','battle':'Смена экипажа отложена до выхода из боя.','no_invite':'Нет действующего приглашения.','expired':'Приглашение истекло.','ocean_campaign_only':'Кампания начинается после входа в Забытый океан.','corsair_crafted':'Комплект «Полуночного корсара» собран.','quest_complete':'Цель завершена. Журнал обновлён.','splinter':'Щепа и петля осмотрены.','fish_mark':'Метка кухни записана.','log':'Запись рейса найдена.','tag':'Зарубка ключа совпала.','live_light':'Живой огонь выбран.','mount':'Крепление установлено.','guard':'Оттиск из караулки получен.','lens':'Угол линзы сверен.','lower_fire':'Нижний огонь горит.','upper_fire':'Верхний огонь горит.','air':'Воздуховод закреплён.','tube':'Тубус поднят.','seal':'Пломба осмотрена.','bulkhead':'Переборка открыта.','mounted':'Сценарный модуль установлен.','target_running':'Мишень движется. Откройте огонь.','journal':'Судовой журнал найден.','sounding':'Промер сверен.','pennant':'Вымпел выбран.','archive':'Архив открыт.','mark':'Веха установлена.','tide':'Приливный маршрут проверен.','hose':'Шланг переставлен.','lamp':'Лампа собрана.','dry_test':'Сухая проверка пройдена.','water_test':'Подводная проверка пройдена.','exit':'Выход выбран.','beacon_off':'Бакен отключён.','hull_checked':'Корпус проверен без обязательного повреждения.','street':'Уровень улицы сопоставлен.','lift':'Подъёмник достигнут.','gear':'Шаг привода выполнен.','pump':'Сектор откачан.','counterweight':'Противовес снят.','chain':'Цепь установлена.','archive_clear':'Линия архива очищена.','assembly':'Противовес собран.','bell':'Колокол поднят.','bell_mode':'Режим проверен.','hospital':'Ведомость прочитана.','mug':'Петля и кружка осмотрены.','tokens':'Регистр жетонов сверен.','e07_1':'Скоба E07_1 снята.','e07_2':'Дощечка E07_2 открыта.','e07_3':'Лист E07_3 открыт.','gunnery_done':'Стрельба принята.','need_trial':'Сначала завершите ход, огонь и крепления.','glass':'Стекло Осипа настроено.','boatman':'Имя лодочника найдено.','channel':'Шурф пройден.','yuna_pin':'Булавка осмотрена со стороны стопора.','ilara_scrap':'Лоскут осмотрен снаружи люка.','tone_recorded':'Чистый тон сохранён.','crew_roles':'Проверка рубки, колокола и ремонта выполнена.','bowl_too_far':'Подойдите к прозрачной чаше.','use_bell':'Ответьте с корабля сигнальным колоколом (B).','moor_to_return':'Подойдите на корабле к порту и остановитесь.','inspect':'Осмотр записан.','buoy_passed':'Створ пройден.','need_rescue_trial':'Осипу нужны записи и пройденный спасательный створ.','cannon_training':'Учебный выстрел подтверждён.'}
for key,value in messages.items():RU[f'campaign.rivercraft.message.{key}']=value

for lang in ['ru_ru','en_us']:
 path=RES/f'assets/rivercraft/lang/{lang}.json'
 data=json.loads(path.read_text(encoding='utf-8'))
 # Preserve edited dialogue and translations. These strings are seed data for missing Russian keys.
 if lang == 'ru_ru':
  for key, value in RU.items():
   data.setdefault(key, value)
 path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')

for item in ['campaign_journal','campaign_cannonball']:
 (RES/f'assets/rivercraft/models/item/{item}.json').write_text(json.dumps({'parent':'minecraft:item/generated','textures':{'layer0':f'rivercraft:item/{item}'}},indent=2)+'\n',encoding='utf-8')
sounds_path=RES/'assets/rivercraft/sounds.json';sounds=json.loads(sounds_path.read_text(encoding='utf-8'))
sounds['campaign_cannon']={'sounds':['rivercraft:hull_creak']}
sounds['campaign_bell']={'sounds':['rivercraft:gate_waking']}
sounds['campaign_whisper']={'sounds':[{'name':'rivercraft:astral_tide','stream':True}]}
sounds_path.write_text(json.dumps(sounds,indent=2)+'\n',encoding='utf-8')

# Original 512px dark-fantasy atlas: abyssal skin, bruised scars, bone armour and cold eyes.
random.seed(7301)
tex=Image.new('RGBA',(512,512));pix=tex.load()
for y in range(512):
 for x in range(512):
  folds=math.sin(x*.105+math.sin(y*.047)*2.1)*math.cos(y*.083)
  pores=math.sin(x*.71+y*.37)*math.sin(y*.53-x*.19)
  n=random.randint(-5,5)
  pix[x,y]=(max(4,19+int(folds*7)+int(pores*3)+n),max(6,22+int(folds*6)+n//2),max(12,34+int(folds*12)+int(pores*4)+n),255)
d=ImageDraw.Draw(tex)
# Armour and fangs use desaturated, chipped bone rather than bright white.
for y in range(0,192):
 for x in range(320,512):
  grain=random.randint(-12,12);crack=8 if (x*3+y*5)%47<2 else 0
  pix[x,y]=(max(35,112+grain-crack),max(38,108+grain-crack),max(43,103+grain-crack),255)
# Mouth cavity: almost black wine-red with a wet central sheen.
for y in range(192,256):
 for x in range(128,256):
  wet=int(10*math.exp(-((x-191)/35)**2))
  pix[x,y]=(13+wet,5+wet//3,15+wet,255)
# Scar tissue and gill slits.
for y in range(192,256):
 for x in range(0,128):
  vein=18 if (x+y*2)%29<3 else 0
  pix[x,y]=(43+vein,27+vein//3,53+vein,255)
# Suckers have pale raised rims and recessed centres.
for y in range(448,512):
 for x in range(0,256):
  ring=int(10*math.sin(x*.32)*math.cos(y*.29))
  pix[x,y]=(72+ring,54+ring//2,78+ring,255)
for cy in range(456,512,16):
 for cx in range(8,256,16):
  d.ellipse((cx-5,cy-5,cx+5,cy+5),fill=(114,91,116,255),outline=(38,31,52,255),width=2)
  d.ellipse((cx-2,cy-2,cx+2,cy+2),fill=(31,24,43,255))
# Emissive eye strips retain bright cores under the entityEyes render pass.
for y in range(192,224):
 for x in range(320,512):
  core=1-abs(y-207)/17
  pix[x,y]=(int(45+95*core),int(145+105*core),int(155+95*core),255)
for x in range(320,512,16):d.line((x,194,x+8,219),fill=(202,255,239,255),width=2)
# Fine abyssal veins are sparse enough to remain readable at world scale.
for i in range(34):
 x=random.randrange(8,310);y=random.randrange(8,190)
 pts=[(x,y)]
 for j in range(random.randrange(3,8)):
  x+=random.randrange(-9,10);y+=random.randrange(5,15);pts.append((x,y))
 d.line(pts,fill=(47,36,70,255),width=1)
tex.save(RES/'assets/rivercraft/textures/entity/kraken.png')

npc=Image.new('RGBA',(64,64),(0,0,0,0));d=ImageDraw.Draw(npc)
d.rectangle((0,0,63,63),fill=(53,43,63,255))
for box,color in [((0,0,31,15),(177,145,116,255)),((32,0,63,15),(54,65,80,255)),((0,16,31,47),(67,52,70,255)),((32,16,63,47),(91,67,57,255)),((0,48,63,63),(43,50,58,255))]:d.rectangle(box,fill=color)
for x in range(64):
 for y in range(64):
  if (x+y)%7==0:
   p=npc.getpixel((x,y));npc.putpixel((x,y),tuple(max(0,c-10) for c in p[:3])+(255,))
d.rectangle((8,6,11,8),fill=(36,43,48,255));d.rectangle((20,6,23,8),fill=(36,43,48,255));d.rectangle((13,10,18,13),fill=(154,118,94,255))
npc.save(RES/'assets/rivercraft/textures/entity/campaign_npc.png')

journal=Image.new('RGBA',(64,64),(0,0,0,0));d=ImageDraw.Draw(journal)
d.polygon([(13,8),(47,5),(54,12),(52,54),(18,58),(10,50)],fill=(40,29,44,255),outline=(182,143,76,255),width=2)
d.polygon([(18,12),(43,10),(47,15),(45,49),(20,51)],fill=(91,61,66,255))
d.line([(18,12),(19,51)],fill=(215,182,109,255),width=3)
d.ellipse((25,20,39,34),outline=(115,204,190,255),width=2);d.arc((29,23,43,36),20,300,fill=(115,204,190,255),width=2)
for y in [40,44,48]:d.line([(25,y),(40,y-1)],fill=(205,173,120,255))
journal.save(RES/'assets/rivercraft/textures/item/campaign_journal.png')
ball=Image.new('RGBA',(32,32),(0,0,0,0));d=ImageDraw.Draw(ball)
d.ellipse((5,5,26,26),fill=(28,31,37,255),outline=(116,104,91,255),width=2);d.ellipse((9,7,17,13),fill=(108,119,125,255));d.line([(7,22),(23,9)],fill=(55,60,66,255),width=2)
ball.save(RES/'assets/rivercraft/textures/item/campaign_cannonball.png')

# Editable Blockbench source mirroring the Java model's sixty-block proportions.
elements=[]
def cube(name,origin,size,uv=(0,0)):
 elements.append({'name':name,'from':origin,'to':[origin[i]+size[i] for i in range(3)],'origin':[0,0,0],'uv_offset':list(uv),'faces':{f:{'uv':[0,0,16,16],'texture':0} for f in ['north','south','east','west','up','down']}})
for name,origin,size,uv in [
 ('mantle',[-10,24,-8],[20,25,16],(0,0)),('lower_trunk',[-12,15,-9],[24,15,18],(72,0)),
 ('upper_mantle',[-8,45,-6.5],[16,11,13],(160,0)),('crown',[-6,55,-5],[12,4,10],(224,0)),
 ('crown_ridge',[-2,58,-2],[4,2,4],(288,0)),('head',[-11,9,-10],[22,15,19],(0,64)),
 ('brow',[-11.5,17,-10.8],[23,4,3],(96,64)),('jaw',[-9,7.5,-10.5],[18,2.5,4],(192,64)),
 ('maw_frame',[-8,8,-11.2],[16,7,2.5],(256,64)),('maw_depth',[-6.5,9,-12],[13,5.5,1],(128,192))]:cube(name,origin,size,uv)
for i in range(6):
 y=27+i*3.7;w=9.8-i*.55
 cube(f'rib_l_{i}',[-w-1,y,-8.9],[2,1,2],(320,0));cube(f'rib_r_{i}',[w-1,y,-8.9],[2,1,2],(352,0))
 cube(f'rib_hook_l_{i}',[-w-1.8,y+.6,-7.8],[1,2.2,1.2],(320,0));cube(f'rib_hook_r_{i}',[w+.8,y+.6,-7.8],[1,2.2,1.2],(352,0))
for i in range(5):cube(f'scar_{i}',[-5.5+i*2.4,31+i*3.2,-8.35],[.65,5,.45],(0,192+(i%2)*32))
for side in [-1,1]:
 s='l' if side<0 else 'r'
 cube('horn_'+s,[-9 if side<0 else 6,47,-3],[3,10,4],(320,32));cube('horn_hook_'+s,[-11 if side<0 else 8,54,-3.5],[3,5,3],(320,32))
 cube('fin_'+s,[-17 if side<0 else 12,22,-2],[5,13,5],(384,32));cube('fin_spike_'+s,[-19 if side<0 else 16,29,-2.5],[3,6,3],(320,64))
for name,x,y,z,w,h in [('eye_l',-8.5,17.8,-11.25,3.6,.8),('eye_r',4.9,17.8,-11.25,3.6,.8),('eye_l2',-7.5,14.8,-11.55,2.8,.65),('eye_r2',4.7,14.8,-11.55,2.8,.65),('eye_l3',-5.8,12.3,-11.75,2,.55),('eye_r3',3.8,12.3,-11.75,2,.55)]:cube(name,[x,y,z],[w,h,.4],(320,192))
for i in range(7):
 x=-6+i*2;h=1.3+(i%3)*.55
 cube(f'fang_top_{i}',[x,13.9-h,-12.35],[.85,h,.8],(320,96))
 if i!=3:cube(f'fang_bottom_{i}',[x+.35,9,-12.35],[.75,1+(i%2)*.55,.8],(352,96))
for a in range(8):
 for j in range(16):
  angle=a*math.pi/4;reach=6.5+j*1.45;r=3.6-j*.18;y=max(.85,10-j*.55)
  cube(f'arm_{a}_{j}',[math.cos(angle)*reach-r,y-r,math.sin(angle)*reach-r],[2*r,2*r,2*r],(64*(j%4),256+64*(a%2)))
  if j>1 and j%2==0:cube(f'sucker_{a}_{j}',[math.cos(angle)*reach-r*.65,y-r-.2,math.sin(angle)*reach-r*.65],[r*1.3,.3,r*1.3],(0,448))
  if j>2 and j%4==1:cube(f'arm_spike_{a}_{j}',[math.cos(angle)*reach-.45,y+r-.1,math.sin(angle)*reach-.45],[.9,1.8+j*.06,.9],(320,128))
bb={'meta':{'format_version':'4.10','model_format':'java_block','box_uv':False},'name':'RiverCraft Kraken 60x60 blocks','resolution':{'width':512,'height':512},'elements':elements,'outliner':[{'name':'Kraken','origin':[0,0,0],'children':list(range(len(elements)))}],'textures':[{'name':'kraken.png','path':'../src/main/resources/assets/rivercraft/textures/entity/kraken.png','uuid':'73c0a6d1-0000-4000-8000-000000000073'}]}
(ROOT/'blockbench_models/kraken.bbmodel').write_text(json.dumps(bb,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')

# Art preview, explicitly a preview rather than a Minecraft screenshot.
im=Image.new('RGB',(1400,1400),(7,12,23));d=ImageDraw.Draw(im)
for y in range(1400):
 d.line((0,y,1400,y),fill=(5+int(y/210),10+int(y/170),21+int(y/100)))
random.seed(7316)
for i in range(180):
 x=random.randrange(1400);y=random.randrange(1200);d.line((x,y,x-9,y+35),fill=(22,35,53),width=1)
# Eight long, tapering arms form a wide silhouette rather than a scaled-up small model.
for a in range(8):
 pts=[];angle=a*math.pi/4
 for j in range(16):
  reach=100+j*25;curl=math.sin(j*.38+a)*.13
  pts.append((700+math.cos(angle+curl)*reach,1030-j*13+math.sin(angle+curl)*reach*.34))
 widths=[max(9,88-j*5) for j in range(16)]
 d.line(pts,fill=(5,7,14),width=96,joint='curve')
 for j in range(15):
  x,y=pts[j];nx,ny=pts[j+1]
  d.line((x,y,nx,ny),fill=(25+j,20+j//2,40+j*2),width=widths[j],joint='curve')
  if j>2 and j%3==1:d.polygon([(x-5,y-widths[j]//2),(x+4,y-widths[j]//2-25),(x+9,y-widths[j]//2)],fill=(102,99,105))
 for x,y in pts[2::3]:d.ellipse((x-12,y+5,x+12,y+17),fill=(82,61,91),outline=(17,14,27),width=3)
# Hooked fins and the towering mantle.
d.polygon([(510,650),(345,760),(390,970),(535,845)],fill=(27,21,42),outline=(82,66,92))
d.polygon([(890,650),(1055,760),(1010,970),(865,845)],fill=(27,21,42),outline=(82,66,92))
d.ellipse((475,285,925,1080),fill=(24,22,39),outline=(75,61,89),width=9)
d.polygon([(525,520),(555,260),(625,155),(700,100),(775,155),(845,260),(875,520)],fill=(25,23,42),outline=(77,63,91))
d.polygon([(555,310),(490,135),(535,155),(600,335)],fill=(101,96,100),outline=(36,32,44))
d.polygon([(845,310),(910,135),(865,155),(800,335)],fill=(101,96,100),outline=(36,32,44))
# Armour ribs, scars and gill openings.
for i in range(6):
 y=490+i*66;inset=i*12
 d.arc((480+inset,y,920-inset,y+145),15,165,fill=(103+i*3,94+i*3,105+i*3),width=13)
 d.line((545+i*18,y+10,520+i*18,y+68),fill=(67,44,72),width=7)
 d.line((855-i*18,y+10,880-i*18,y+68),fill=(67,44,72),width=7)
# Heavy brow and six narrow eyes, with a restrained cyan bloom.
d.polygon([(495,555),(610,505),(700,535),(790,505),(905,555),(875,650),(525,650)],fill=(20,18,32),outline=(72,56,79))
glow=Image.new('RGBA',im.size,(0,0,0,0));g=ImageDraw.Draw(glow)
eye_boxes=[(535,582,620,600),(780,582,865,600),(560,622,632,637),(768,622,840,637),(592,655,646,667),(754,655,808,667)]
for box in eye_boxes:g.ellipse(box,fill=(71,241,222,210))
im=Image.alpha_composite(im.convert('RGBA'),glow.filter(ImageFilter.GaussianBlur(22)));d=ImageDraw.Draw(im)
for box in eye_boxes:
 d.polygon([(box[0],box[1]+5),(box[2],box[1]),(box[2]-10,box[3]),(box[0]+8,box[3]-2)],fill=(126,244,224,255))
 d.line((box[0]+12,box[1]+5,box[2]-14,box[1]+4),fill=(224,255,239,255),width=3)
# Deep mouth and uneven fangs.
d.rounded_rectangle((555,700,845,925),65,fill=(7,5,12),outline=(75,44,61),width=10)
d.ellipse((610,790,790,900),fill=(27,8,24))
for i in range(7):
 x=570+i*42;h=44+(i%3)*18
 d.polygon([(x,715),(x+24,715),(x+13,715+h)],fill=(166,157,145),outline=(59,51,54))
 if i!=3:d.polygon([(x+8,915),(x+31,915),(x+20,915-h//2)],fill=(133,126,121))
# Sea mist anchors the scale without implying an in-game screenshot.
fog=Image.new('RGBA',im.size,(0,0,0,0));f=ImageDraw.Draw(fog)
for i in range(12):
 y=1060+i*24;f.ellipse((-180,y,1580,y+115),fill=(39,62,77,max(3,30-i*2)))
im=Image.alpha_composite(im,fog.filter(ImageFilter.GaussianBlur(20)));d=ImageDraw.Draw(im)
d.text((34,1350),'RIVERCRAFT / KRAKEN / 60 x 60 BLOCKS / EDITABLE BLOCKBENCH SOURCE',fill=(111,135,145,255))
im.convert('RGB').save(ROOT/'blockbench_models/previews/kraken.png')
print(f'Campaign assets generated: {len(RU)} localized keys, {len(elements)} editable model elements')
