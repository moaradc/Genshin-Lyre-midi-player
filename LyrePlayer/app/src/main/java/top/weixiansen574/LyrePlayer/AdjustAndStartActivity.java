
package top.weixiansen574.LyrePlayer;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.Settings;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

import javax.sound.midi.InvalidMidiDataException;

import top.weixiansen574.LyrePlayer.enums.InvalidKeySetting;
import top.weixiansen574.LyrePlayer.enums.MusicInstrumentType;
import top.weixiansen574.LyrePlayer.midi.MidiProcessor;
import top.weixiansen574.LyrePlayer.midi.Note;
import top.weixiansen574.LyrePlayer.util.AccessibilityUtil;
import top.weixiansen574.LyrePlayer.util.NoteListStorage;

public class AdjustAndStartActivity extends AppCompatActivity implements View.OnClickListener {
    Spinner spinner1;
    Spinner spinner2;
    Spinner spinner3;
    Spinner spinner4;
    Spinner spinner5;
    Spinner spinner6;
    Spinner spinner7;
    RadioGroup blackKeySettings;
    RadioGroup rg_musicInstrumentType;
    //琴（风物之诗琴/镜花之琴/老旧的诗琴）的音域选择卡片，笛子为单排7键，不需要该卡片
    CardView rangeCard;
    //坐标卡片中的键位示意图，笛子与琴使用不同的图片
    ImageView keyMapImage;
    TextView fluteCoordinateHint;
    Button flutePreviewButton;
    float speed = -1;
    int transposition = 11;
    int currentTransposition = -1;
    SharedPreferences midi_info;
    SharedPreferences keyCoordinates;
    SharedPreferences music_speed_list;
    static Uri midiUri;
    static String midiName;
    FloatListManager floatListManager;
    MusicInstrumentType currentInstrumentType = MusicInstrumentType.lyre;

    //笛子音色试听（音频来自需求中提供的2.txt，已提取为raw资源）
    private SoundPool fluteSoundPool;
    private final int[] fluteSoundIds = new int[7];
    private int flutePreviewIndex = 0;
    private final Handler flutePreviewHandler = new Handler(Looper.getMainLooper());
    private final Runnable flutePreviewRunnable = new Runnable() {
        @Override
        public void run() {
            if (fluteSoundPool == null) {
                return;
            }
            if (flutePreviewIndex >= fluteSoundIds.length) {
                flutePreviewIndex = 0;
                return;
            }
            int soundId = fluteSoundIds[flutePreviewIndex];
            if (soundId != 0) {
                fluteSoundPool.play(soundId, 1f, 1f, 1, 0, 1f);
            }
            flutePreviewIndex++;
            if (flutePreviewIndex < fluteSoundIds.length) {
                flutePreviewHandler.postDelayed(this, 280);
            } else {
                flutePreviewIndex = 0;
            }
        }
    };

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        //工具栏返回上一级按钮
        if (item.getItemId() == 16908332) {
            finish();
        }
        return true;
    }

    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            midiUri = data.getData();
            String path = midiUri.getPath();
            midiName = path.substring(path.lastIndexOf("/") + 1);
            Toast.makeText(this, "" + getString(R.string.filename) + midiName, Toast.LENGTH_SHORT).show();
            if (!midiName.endsWith(".mid")) {
                //检测文件名
                new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(getString(R.string.file_mame_waning)).setMessage(getString(R.string.file_name_warning_message) + midiName + getString(R.string.file_name_warning_message1)).setPositiveButton(R.string.show_help, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        startActivity(new Intent(AdjustAndStartActivity.this, FileHelp.class));
                    }
                }).setNeutralButton(R.string.got_it, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {

                    }
                }).show();
            }
        } catch (RuntimeException e) {
            //如果没有选择到文件
            e.printStackTrace();
            new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(R.string.nmyxzwj).setMessage(R.string.nmyxzwj_msg).setPositiveButton(getString(R.string.show_help), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialogInterface, int i) {
                    finish();
                    startActivity(new Intent(AdjustAndStartActivity.this, FileHelp.class));
                }
            }).setNeutralButton(getString(R.string.cancel), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialogInterface, int i) {
                    finish();
                }
            }).setCancelable(false).show();

        }
        System.out.println("result uri:" + midiUri);


    }

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        //判断是否是旋转屏幕
        if (savedInstanceState == null) {
            Intent intent0 = getIntent();
            if (!intent0.getBooleanExtra("open_file", false)) {
                //intent调用系统文件管理器，选择midi文件
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("audio/midi");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(intent, 1);
            } else {
                //被intent启动，直接从URI里获取input stream
                midiUri = intent0.getData();
                String path = midiUri.getEncodedPath();
                midiName = path.substring(path.lastIndexOf("/") + 1);
                midiName = Uri.decode(midiName);
                System.out.println(fileHead4Byte());
                //判断是否是midi文件
                if (!fileHead4Byte().equals("4d 54 68 64 ")) {
                    new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(R.string.stxzfmidiwj).setMessage(R.string.stxzfmidiwj_msg).setPositiveButton(getString(R.string.got_it), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialogInterface, int i) {
                            finish();
                        }
                    }).setCancelable(false).show();
                }
                Toast.makeText(this, getString(R.string.filename) + midiName, Toast.LENGTH_SHORT).show();
            }
        }
        this.setContentView(R.layout.activity_adjust_and_start_new);
        midi_info = getSharedPreferences("midi_info", Context.MODE_PRIVATE);
        music_speed_list = getSharedPreferences("music_speed_list", Context.MODE_PRIVATE);
        keyCoordinates = getSharedPreferences("key_coordinates", Context.MODE_PRIVATE);
        floatListManager = new FloatListManager(AdjustAndStartActivity.this);

        TextView textView = (TextView) findViewById(R.id.textView);
        Button start = (Button) findViewById(R.id.start);
        start.setOnClickListener(this);
        final TextView tanspositionText = findViewById(R.id.tansposition_text);

        spinner1 = (Spinner) this.findViewById(R.id.spinner1);
        spinner2 = (Spinner) this.findViewById(R.id.spinner2);
        spinner3 = (Spinner) this.findViewById(R.id.spinner3);
        spinner4 = (Spinner) this.findViewById(R.id.spinner4);
        spinner5 = (Spinner) this.findViewById(R.id.spinner5);
        spinner6 = (Spinner) this.findViewById(R.id.spinner6);
        spinner7 = (Spinner) this.findViewById(R.id.spinner7);
        this.setSpinner(spinner1, R.array.spinner1_array, 0);
        this.setSpinner(spinner2, R.array.spinner2_array, 0);
        this.setSpinner(spinner3, R.array.spinner3_array, 0);
        this.setSpinner(spinner4, R.array.spinner4_array, 1);
        this.setSpinner(spinner5, R.array.spinner5_array, 2);
        this.setSpinner(spinner6, R.array.spinner6_array, 1);
        this.setSpinner(spinner7, R.array.spinner7_array, 0);
        blackKeySettings = (RadioGroup) findViewById(R.id.black_key_settings);
        rg_musicInstrumentType = findViewById(R.id.music_instrument_type);
        rangeCard = findViewById(R.id.range_card);
        keyMapImage = findViewById(R.id.key_map);
        fluteCoordinateHint = findViewById(R.id.flute_coordinate_hint);
        flutePreviewButton = findViewById(R.id.flute_preview);
        final EditText x1 = findViewById(R.id.x1);
        final EditText x2 = findViewById(R.id.x2);
        final EditText x3 = findViewById(R.id.x3);
        final EditText x4 = findViewById(R.id.x4);
        final EditText x5 = findViewById(R.id.x5);
        final EditText x6 = findViewById(R.id.x6);
        final EditText x7 = findViewById(R.id.x7);
        final EditText y1 = findViewById(R.id.y1);
        final EditText y2 = findViewById(R.id.y2);
        final EditText y3 = findViewById(R.id.y3);

        //笛子音色试听
        initFlutePreview();
        flutePreviewButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopFlutePreview();
                Toast.makeText(AdjustAndStartActivity.this, R.string.flute_preview_toast, Toast.LENGTH_SHORT).show();
                flutePreviewIndex = 0;
                flutePreviewHandler.post(flutePreviewRunnable);
            }
        });

        //切换乐器时同步切换音域卡片、键位图和坐标输入项
        rg_musicInstrumentType.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                updateInstrumentUi();
            }
        });

        //根据当前乐器加载对应的坐标；琴仍支持按分辨率自动填写，笛子需要用户自行测量一行坐标
        updateInstrumentUi();

        Button startSettings = findViewById(R.id.launch_setting);
        startSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(getPackageManager().getLaunchIntentForPackage("com.android.settings")));
            }
        });
        //保存坐标
        Button saveCoordinates = findViewById(R.id.save_coordinates);
        saveCoordinates.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                saveCoordinates();
            }
        });
        Button analyze = findViewById(R.id.analyze);
        //自助移调
        analyze.setOnClickListener(new View.OnClickListener() {

            @Override
            public void onClick(View view) {
                final ProgressDialog analyzing = new ProgressDialog(AdjustAndStartActivity.this).show(AdjustAndStartActivity.this, getString(R.string.analyzing), getString(R.string.analyzing_msg), false, true);
                analyzing.show();
                final String[] tanspositionString = {"+11", "+10", "+9", "+8", "+7", "+6", "+5", "+4", "+3", "+2", "+1", "0", "-1", "-2", "-3", "-4", "-5", "-6", "-7", "-8", "-9", "-10", "-11"};
                //在界面线程中读取一次设置，避免在子线程中访问控件
                final MusicInstrumentType instrumentType = getMusicInstrumentType();
                final int[] spinnerSettings = getSpinnerSettings();

                final Handler hand = new Handler(Looper.myLooper()) {
                    public void handleMessage(Message msg) {
                        analyzing.dismiss();
                        if (msg.what == 1) {
                            new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(R.string.please_select_an_offset).setSingleChoiceItems(tanspositionString, transposition, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialogInterface, int i) {
                                    currentTransposition = i;
                                }

                            }).setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialogInterface, int i) {
                                }
                            }).setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialogInterface, int i) {
                                    if (currentTransposition == -1) {
                                        transposition = 11;
                                    } else {
                                        transposition = currentTransposition;
                                    }
                                    tanspositionText.setText(getString(R.string.note_transposition) + ((11 - transposition) > 0 ? "+" : "") + (11 - transposition));
                                }
                            }).show();
                        } else if (msg.what == 0) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    AlertDialog.Builder alertDialog = new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(R.string.file_data_is_corrupted).setMessage(getString(R.string.tshbsyxdmidiwj) + fileHead4Byte() + "正常为：4d 54 68 64").setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface dialogInterface, int i) {
                                            finish();
                                        }
                                    });
                                    alertDialog.setCancelable(false);
                                    alertDialog.show();
                                }
                            });
                        }
                    }
                };
                Thread analyzeBlackKeyThread = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        ArrayList<Note> noteArrayList = MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri);
                        if (noteArrayList != null) {
                            for (int i = 0; i < tanspositionString.length; i++) {
                                int blackKeyQuantity;
                                if (instrumentType == MusicInstrumentType.lyre) {
                                    blackKeyQuantity = MidiProcessor.analyzeBlackKeyQuantity(noteArrayList, (11 - i));
                                    tanspositionString[i] += ("  " + getString(R.string.black_quantity) + (blackKeyQuantity / 2));
                                } else if (instrumentType == MusicInstrumentType.oldLyre) {
                                    blackKeyQuantity = MidiProcessor.analyzeInvalidKeyQuantityForOldLyre(noteArrayList, (11 - i), spinnerSettings);
                                    tanspositionString[i] += ("  " + getString(R.string.black_quantity) + (blackKeyQuantity / 2));
                                } else if (instrumentType == MusicInstrumentType.flute) {
                                    //笛子的黑键数直接显示实际数量，不做除2处理
                                    blackKeyQuantity = MidiProcessor.analyzeInvalidKeyQuantityForFlute(noteArrayList, (11 - i));
                                    tanspositionString[i] += ("  " + getString(R.string.black_quantity) + blackKeyQuantity);
                                }
                            }
                            hand.sendEmptyMessage(1);
                        } else {
                            //读取失败时关闭进度框，避免一直转圈
                            hand.sendEmptyMessage(2);
                        }
                    }
                });
                analyzeBlackKeyThread.setName("analyzeBlackKey");
                analyzeBlackKeyThread.start();
            }

        });
        analyze.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                new Thread(() -> {
                    try {
                        MidiProcessor.toNoteList(getContentResolver().openInputStream(midiUri));
                    } catch (InvalidMidiDataException e) {
                        e.printStackTrace();
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }).start();
                return false;
            }
        });
        //保存到列表
        Button save_to_list = findViewById(R.id.save_to_list);
        save_to_list.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                View view = View.inflate(AdjustAndStartActivity.this, R.layout.edit_text, null);
                final EditText text = view.findViewById(R.id.edit_text);
                text.setText(midiName.replace(".mid", ""));
                new AlertDialog.Builder(AdjustAndStartActivity.this)
                        .setTitle("请输入你要保存的名字")
                        .setView(view)
                        .setPositiveButton("确定", new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                // 获取输入框的内容
                                final String saveName = text.getText().toString().trim();
                                if (saveName.isEmpty()) {
                                    Toast.makeText(AdjustAndStartActivity.this, R.string.mingchengbunengweikong, Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                final MusicInstrumentType instrumentType = getMusicInstrumentType();
                                final int selectedTransposition = transposition;
                                final int[] spinnerSettings = getSpinnerSettings();
                                final InvalidKeySetting invalidKeySetting = getInvalidKeySettings();
                                Thread processMidiThread = new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        ArrayList<Note> noteList = null;
                                        if (instrumentType == MusicInstrumentType.lyre) {
                                            noteList = MidiProcessor.toLyreNoteList(MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri), selectedTransposition, spinnerSettings, invalidKeySetting);
                                        } else if (instrumentType == MusicInstrumentType.oldLyre) {
                                            noteList = MidiProcessor.toOldLyreNoteList(MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri), selectedTransposition, spinnerSettings, invalidKeySetting);
                                        } else if (instrumentType == MusicInstrumentType.flute) {
                                            noteList = MidiProcessor.toFluteNoteList(MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri), selectedTransposition, invalidKeySetting);
                                        }
                                        if (noteList == null || noteList.isEmpty()) {
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    Toast.makeText(AdjustAndStartActivity.this, R.string.empty_note_list, Toast.LENGTH_LONG).show();
                                                }
                                            });
                                            return;
                                        }
                                        int musicType;
                                        if (instrumentType == MusicInstrumentType.lyre) {
                                            musicType = FloatListManager.MI_TYPE_LYRE;
                                        } else if (instrumentType == MusicInstrumentType.oldLyre) {
                                            musicType = FloatListManager.MI_TYPE_OLD_LYRE;
                                        } else {
                                            musicType = FloatListManager.MI_TYPE_FLUTE;
                                        }
                                        if (floatListManager.insertMusic(saveName, musicType, noteList)) {
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    Toast.makeText(AdjustAndStartActivity.this, saveName + "  已保存到播放列表", Toast.LENGTH_SHORT).show();
                                                }
                                            });
                                        } else {
                                            runOnUiThread(new Runnable() {
                                                @Override
                                                public void run() {
                                                    Toast.makeText(AdjustAndStartActivity.this, saveName + "  保存失败", Toast.LENGTH_SHORT).show();
                                                }
                                            });
                                        }

                                    }
                                });
                                processMidiThread.setName("processMidi");
                                processMidiThread.start();
                            }
                        })
                        .setNegativeButton("取消", new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                            }
                        }).show();
            }
        });
    }

    /**
     * 根据当前选中的乐器刷新界面：
     * 1. 笛子隐藏“选择钢琴按键对应原神键位的范围”卡片（笛子只有一排）；
     * 2. 笛子隐藏y2/y3，只保留一行y坐标；
     * 3. 切换键位示意图和坐标提示；
     * 4. 加载该乐器独立保存的坐标。
     */
    private void updateInstrumentUi() {
        currentInstrumentType = getMusicInstrumentType();
        boolean isFlute = currentInstrumentType == MusicInstrumentType.flute;
        rangeCard.setVisibility(isFlute ? View.GONE : View.VISIBLE);
        findViewById(R.id.y2).setVisibility(isFlute ? View.GONE : View.VISIBLE);
        findViewById(R.id.y3).setVisibility(isFlute ? View.GONE : View.VISIBLE);
        fluteCoordinateHint.setVisibility(isFlute ? View.VISIBLE : View.GONE);
        flutePreviewButton.setVisibility(isFlute ? View.VISIBLE : View.GONE);
        keyMapImage.setImageResource(isFlute ? R.drawable.flute_key_map : R.drawable.key_map);
        if (!isFlute) {
            stopFlutePreview();
        }
        loadCoordinates(currentInstrumentType);
    }

    private void loadCoordinates(MusicInstrumentType type) {
        EditText x1 = findViewById(R.id.x1);
        EditText x2 = findViewById(R.id.x2);
        EditText x3 = findViewById(R.id.x3);
        EditText x4 = findViewById(R.id.x4);
        EditText x5 = findViewById(R.id.x5);
        EditText x6 = findViewById(R.id.x6);
        EditText x7 = findViewById(R.id.x7);
        EditText y1 = findViewById(R.id.y1);
        EditText y2 = findViewById(R.id.y2);
        EditText y3 = findViewById(R.id.y3);

        if (type == MusicInstrumentType.flute) {
            if (keyCoordinates.contains("flute_x1")) {
                x1.setText(String.valueOf(keyCoordinates.getInt("flute_x1", 0)));
                x2.setText(String.valueOf(keyCoordinates.getInt("flute_x2", 0)));
                x3.setText(String.valueOf(keyCoordinates.getInt("flute_x3", 0)));
                x4.setText(String.valueOf(keyCoordinates.getInt("flute_x4", 0)));
                x5.setText(String.valueOf(keyCoordinates.getInt("flute_x5", 0)));
                x6.setText(String.valueOf(keyCoordinates.getInt("flute_x6", 0)));
                x7.setText(String.valueOf(keyCoordinates.getInt("flute_x7", 0)));
                y1.setText(String.valueOf(keyCoordinates.getInt("flute_y1", 0)));
            } else {
                //笛子的游戏内键位与琴不同，不能直接套用琴的分辨率坐标，需用户自行测量
                clearCoordinates(x1, x2, x3, x4, x5, x6, x7, y1, y2, y3);
            }
            y2.setText("");
            y3.setText("");
        } else {
            if (keyCoordinates.contains("x1")) {
                x1.setText(String.valueOf(keyCoordinates.getInt("x1", 0)));
                x2.setText(String.valueOf(keyCoordinates.getInt("x2", 0)));
                x3.setText(String.valueOf(keyCoordinates.getInt("x3", 0)));
                x4.setText(String.valueOf(keyCoordinates.getInt("x4", 0)));
                x5.setText(String.valueOf(keyCoordinates.getInt("x5", 0)));
                x6.setText(String.valueOf(keyCoordinates.getInt("x6", 0)));
                x7.setText(String.valueOf(keyCoordinates.getInt("x7", 0)));
                y1.setText(String.valueOf(keyCoordinates.getInt("y1", 0)));
                y2.setText(String.valueOf(keyCoordinates.getInt("y2", 0)));
                y3.setText(String.valueOf(keyCoordinates.getInt("y3", 0)));
            } else {
                //自动填写坐标，根据屏幕分辨率
                autoFillLyreCoordinates(x1, x2, x3, x4, x5, x6, x7, y1, y2, y3);
            }
        }
    }

    private void autoFillLyreCoordinates(EditText x1, EditText x2, EditText x3, EditText x4, EditText x5, EditText x6, EditText x7, EditText y1, EditText y2, EditText y3) {
        try {
            InputStream inputStream = getResources().getAssets().open("ResolutionCoordinateMapping.json");
            byte[] buffer = new byte[inputStream.available()];
            inputStream.read(buffer, 0, inputStream.available());
            inputStream.close();
            String JSONString = new String(buffer);
            JSONObject coordinateMappingJSON = JSON.parseObject(JSONString);
            String resolution = getResolution();
            if (coordinateMappingJSON.containsKey(resolution)) {
                Toast.makeText(this, "已根据您的屏幕分辨率：" + resolution + "自动填写坐标！（需自行保存）", Toast.LENGTH_LONG).show();
                JSONObject coordinatesJSON = coordinateMappingJSON.getJSONObject(resolution);
                x1.setText(coordinatesJSON.getString("x1"));
                x2.setText(coordinatesJSON.getString("x2"));
                x3.setText(coordinatesJSON.getString("x3"));
                x4.setText(coordinatesJSON.getString("x4"));
                x5.setText(coordinatesJSON.getString("x5"));
                x6.setText(coordinatesJSON.getString("x6"));
                x7.setText(coordinatesJSON.getString("x7"));
                y1.setText(coordinatesJSON.getString("y1"));
                y2.setText(coordinatesJSON.getString("y2"));
                y3.setText(coordinatesJSON.getString("y3"));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void clearCoordinates(EditText x1, EditText x2, EditText x3, EditText x4, EditText x5, EditText x6, EditText x7, EditText y1, EditText y2, EditText y3) {
        x1.setText("");
        x2.setText("");
        x3.setText("");
        x4.setText("");
        x5.setText("");
        x6.setText("");
        x7.setText("");
        y1.setText("");
        y2.setText("");
        y3.setText("");
    }

    private boolean hasSavedCoordinates(MusicInstrumentType type) {
        String prefix = type == MusicInstrumentType.flute ? "flute_" : "";
        return keyCoordinates.contains(prefix + "x1") && keyCoordinates.getInt(prefix + "x1", 0) > 0;
    }

    private int parseCoordinate(EditText editText) {
        return Integer.parseInt(editText.getText().toString().trim());
    }

    private void saveCoordinates() {
        MusicInstrumentType type = getMusicInstrumentType();
        boolean isFlute = type == MusicInstrumentType.flute;
        EditText x1 = findViewById(R.id.x1);
        EditText x2 = findViewById(R.id.x2);
        EditText x3 = findViewById(R.id.x3);
        EditText x4 = findViewById(R.id.x4);
        EditText x5 = findViewById(R.id.x5);
        EditText x6 = findViewById(R.id.x6);
        EditText x7 = findViewById(R.id.x7);
        EditText y1 = findViewById(R.id.y1);
        EditText y2 = findViewById(R.id.y2);
        EditText y3 = findViewById(R.id.y3);
        SharedPreferences.Editor editor = keyCoordinates.edit();
        try {
            String prefix = isFlute ? "flute_" : "";
            editor.putInt(prefix + "x1", parseCoordinate(x1)).
                    putInt(prefix + "x2", parseCoordinate(x2)).
                    putInt(prefix + "x3", parseCoordinate(x3)).
                    putInt(prefix + "x4", parseCoordinate(x4)).
                    putInt(prefix + "x5", parseCoordinate(x5)).
                    putInt(prefix + "x6", parseCoordinate(x6)).
                    putInt(prefix + "x7", parseCoordinate(x7)).
                    putInt(prefix + "y1", parseCoordinate(y1));
            if (!isFlute) {
                editor.putInt("y2", parseCoordinate(y2)).
                        putInt("y3", parseCoordinate(y3));
            }
            editor.commit();
            Toast.makeText(AdjustAndStartActivity.this, R.string.saved_successfully, Toast.LENGTH_LONG).show();
        } catch (NumberFormatException e) {
            e.printStackTrace();
            new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(R.string.save_failed).setMessage(R.string.save_failed_msg).setPositiveButton(R.string.got_it, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialogInterface, int i) {

                }
            }).show();
        }
    }

    private void initFlutePreview() {
        if (fluteSoundPool != null) {
            return;
        }
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        fluteSoundPool = new SoundPool.Builder()
                .setMaxStreams(1)
                .setAudioAttributes(audioAttributes)
                .build();
        fluteSoundIds[0] = fluteSoundPool.load(this, R.raw.flute_do, 1);
        fluteSoundIds[1] = fluteSoundPool.load(this, R.raw.flute_re, 1);
        fluteSoundIds[2] = fluteSoundPool.load(this, R.raw.flute_mi, 1);
        fluteSoundIds[3] = fluteSoundPool.load(this, R.raw.flute_fa, 1);
        fluteSoundIds[4] = fluteSoundPool.load(this, R.raw.flute_so, 1);
        fluteSoundIds[5] = fluteSoundPool.load(this, R.raw.flute_la, 1);
        fluteSoundIds[6] = fluteSoundPool.load(this, R.raw.flute_ti, 1);
    }

    private void stopFlutePreview() {
        flutePreviewHandler.removeCallbacks(flutePreviewRunnable);
        flutePreviewIndex = 0;
        if (fluteSoundPool != null) {
            fluteSoundPool.autoPause();
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        //旋转屏幕后RadioGroup会恢复选中项，这里再同步一次乐器相关的界面
        updateInstrumentUi();
    }

    @Override
    protected void onDestroy() {
        stopFlutePreview();
        if (fluteSoundPool != null) {
            fluteSoundPool.release();
            fluteSoundPool = null;
        }
        super.onDestroy();
    }

    public void setSpinner(Spinner spinner, int textArrayResId, int selection) {
        ArrayAdapter adapter = ArrayAdapter.createFromResource(this, textArrayResId, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selection);


    }

    //处理midi&打开悬浮窗
    @Override
    public void onClick(View view) {
        if (!hasSavedCoordinates(currentInstrumentType)) {
            int messageResId = currentInstrumentType == MusicInstrumentType.flute
                    ? R.string.flute_coordinate_empty
                    : R.string.Error_coordinates_are_empty_msg;
            new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(R.string.Error_coordinates_are_empty).setMessage(messageResId).setPositiveButton(R.string.got_it, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialogInterface, int i) {

                }
            }).show();
        } else {
            //判断是否有悬浮窗权限
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                new AlertDialog.Builder(this).setTitle(R.string.floating_window_permission_is_required).setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivityForResult(intent, 100);
                    }
                }).show();
            } else {
                //已经有权限，可以直接显示悬浮窗
                //判断是否有无障碍权限
                if (AccessibilityUtil.checkPermission(AdjustAndStartActivity.this)) {
                    midi_info.edit().putBoolean("isMusicList", false).commit();
                    final MusicInstrumentType instrumentType = getMusicInstrumentType();
                    final int selectedTransposition = transposition;
                    final int[] spinnerSettings = getSpinnerSettings();
                    final InvalidKeySetting invalidKeySetting = getInvalidKeySettings();
                    Thread processMidiThread = new Thread(new Runnable() {
                        @Override
                        public void run() {
                            ArrayList<Note> noteList = null;
                            if (instrumentType == MusicInstrumentType.lyre) {
                                noteList = MidiProcessor.toLyreNoteList(MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri), selectedTransposition, spinnerSettings, invalidKeySetting);
                            } else if (instrumentType == MusicInstrumentType.oldLyre) {
                                noteList = MidiProcessor.toOldLyreNoteList(MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri), selectedTransposition, spinnerSettings, invalidKeySetting);
                            } else if (instrumentType == MusicInstrumentType.flute) {
                                noteList = MidiProcessor.toFluteNoteList(MidiProcessor.processorToNoteListAndHandleExceptions(AdjustAndStartActivity.this, getContentResolver(), midiUri), selectedTransposition, invalidKeySetting);
                            }
                            if (noteList == null || noteList.isEmpty()) {
                                runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        Toast.makeText(AdjustAndStartActivity.this, R.string.empty_note_list, Toast.LENGTH_LONG).show();
                                    }
                                });
                                return;
                            }
                            long noteListId = NoteListStorage.putNoteList(noteList);
                            int musicType;
                            if (instrumentType == MusicInstrumentType.lyre) {
                                musicType = FloatListManager.MI_TYPE_LYRE;
                            } else if (instrumentType == MusicInstrumentType.oldLyre) {
                                musicType = FloatListManager.MI_TYPE_OLD_LYRE;
                            } else {
                                musicType = FloatListManager.MI_TYPE_FLUTE;
                            }
                            final int finalMusicType = musicType;
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    Intent intent = new Intent(AdjustAndStartActivity.this, FloatingButtonService.class);
                                    intent.putExtra("name", midiName);
                                    intent.putExtra("noteListKey", noteListId);
                                    intent.putExtra("instrumentType", finalMusicType);
                                    startService(intent);
                                }
                            });
                        }
                    });
                    processMidiThread.setName("processMidi");
                    processMidiThread.start();
                    //processAndSave("lyreNotes");
                }
            }
        }
    }

    public String fileHead4Byte() {
        String _4byte = "";
        try {
            InputStream inputStream = getContentResolver().openInputStream(midiUri);
            for (int i = 0; i < 4; i++) {
                _4byte += (Integer.toHexString(inputStream.read() & 0xff) + " ");
            }
            return _4byte;
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }
        return "";
    }

    public int[] getSpinnerSettings() {
        int[] settings = new int[7];//{1,1,1,2,3,3,3};
        if (spinner1.getSelectedItemPosition() == 0) {
            settings[0] = 1;
        } else if (spinner1.getSelectedItemPosition() == 1) {
            settings[0] = -1;
        }
        if (spinner2.getSelectedItemPosition() == 0) {
            settings[1] = 1;
        } else if (spinner2.getSelectedItemPosition() == 1) {
            settings[1] = -1;
        }
        if (spinner3.getSelectedItemPosition() == 0) {
            settings[2] = 1;
        } else if (spinner3.getSelectedItemPosition() == 1) {
            settings[2] = 2;
        }

        if (spinner4.getSelectedItemPosition() == 0) {
            settings[3] = 1;
        } else if (spinner4.getSelectedItemPosition() == 1) {
            settings[3] = 2;
        } else if (spinner4.getSelectedItemPosition() == 2) {
            settings[3] = 3;
        }

        if (spinner5.getSelectedItemPosition() == 0) {
            settings[4] = 1;
        } else if (spinner5.getSelectedItemPosition() == 1) {
            settings[4] = 2;
        } else if (spinner5.getSelectedItemPosition() == 2) {
            settings[4] = 3;
        }

        if (spinner6.getSelectedItemPosition() == 0) {
            settings[5] = 2;
        } else if (spinner6.getSelectedItemPosition() == 1) {
            settings[5] = 3;
        } else if (spinner6.getSelectedItemPosition() == 2) {
            settings[5] = -1;
        }
        if (spinner7.getSelectedItemPosition() == 0) {
            settings[6] = 1;
        } else if (spinner7.getSelectedItemPosition() == 1) {
            settings[6] = -1;
        }
        return settings;
    }

    private InvalidKeySetting getInvalidKeySettings() {
        switch (blackKeySettings.getCheckedRadioButtonId()) {
            case R.id.cb1:
                return InvalidKeySetting.leftAndRight;
            case R.id.cb2:
                return InvalidKeySetting.left;
            case R.id.cb3:
                return InvalidKeySetting.right;
            case R.id.cb4:
                return InvalidKeySetting.no;
        }
        return InvalidKeySetting.no;
    }

    private MusicInstrumentType getMusicInstrumentType() {
        switch (rg_musicInstrumentType.getCheckedRadioButtonId()) {
            case R.id.cb_lyre:
                return MusicInstrumentType.lyre;
            case R.id.cb_old_lrye:
                return MusicInstrumentType.oldLyre;
            case R.id.cb_flute:
                return MusicInstrumentType.flute;
        }
        return MusicInstrumentType.lyre;
    }


    private void dialog(final String title, final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                AlertDialog.Builder alertDialog = new AlertDialog.Builder(AdjustAndStartActivity.this).setTitle(title).setMessage(message).setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialogInterface, int i) {
                    }
                });
                alertDialog.show();
            }
        });
    }

    public String getResolution() {
        WindowManager windowManager = getWindow().getWindowManager();
        Point point = new Point();
        windowManager.getDefaultDisplay().getRealSize(point);
        int width = point.x;
        int height = point.y;
        return height + "*" + width;
    }

}
